package com.adecosystem.adhub;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Service
public class AdHubManagementService {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final String adBaseUrl;
    private final String shopBaseUrl;

    public AdHubManagementService(JdbcTemplate jdbc,
                                  PasswordEncoder passwordEncoder,
                                  @Value("${app.adhub.base-url}") String adBaseUrl,
                                  @Value("${app.shop.base-url}") String shopBaseUrl) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.adBaseUrl = adBaseUrl;
        this.shopBaseUrl = shopBaseUrl;
    }

    // ------------------------------------------------------------------ members
    public List<Map<String, Object>> listMembers() {
        return jdbc.queryForList("SELECT member_id, member_type, member_name, site_url, contact_name, contact_phone, app_id, app_secret, status, created_at FROM member ORDER BY created_at DESC");
    }

    @Transactional
    public Map<String, Object> createMember(Map<String, Object> body) {
        String type = text(body.get("member_type"), "会员类型").toUpperCase();
        if (!"ECOMMERCE".equals(type) && !"MEDIA".equals(type)) {
            throw new ApiException("会员类型只能是 ECOMMERCE 或 MEDIA");
        }
        String name = text(body.get("member_name"), "会员名称");
        String siteUrl = optional(body.get("site_url"));
        String loginName = text(body.get("login_name"), "后台账号");
        String password = text(body.get("password"), "后台密码");
        if (password.length() < 6) {
            throw new ApiException("后台密码至少 6 位");
        }
        if (!jdbc.queryForList("SELECT account_id FROM b_end_account WHERE login_name = ?", loginName).isEmpty()) {
            throw new ApiException("后台账号已存在");
        }
        String memberId = Ids.next("mem");
        String appId = Ids.next("app");
        String appSecret = Ids.next("sec");
        jdbc.update("INSERT INTO member(member_id, member_type, member_name, site_url, contact_name, contact_phone, app_id, app_secret, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)",
                memberId, type, name, siteUrl, optional(body.get("contact_name")), optional(body.get("contact_phone")), appId, appSecret, TimeUtils.now());
        String role = "ECOMMERCE".equals(type) ? "ADVERTISER" : "PUBLISHER";
        String accountId = Ids.next("ba");
        jdbc.update("INSERT INTO b_end_account(account_id, member_id, login_name, password_hash, role, status, created_at) VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?)",
                accountId, memberId, loginName, passwordEncoder.encode(password), role, TimeUtils.now());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("member_id", memberId);
        data.put("app_id", appId);
        data.put("app_secret", appSecret);
        data.put("member_type", type);
        data.put("member_name", name);
        data.put("login_name", loginName);
        data.put("role", role);
        data.put("account_id", accountId);
        return data;
    }

    public void setMemberStatus(String memberId, String status) {
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw new ApiException("会员状态只能是 ACTIVE 或 DISABLED");
        }
        int changed = jdbc.update("UPDATE member SET status = ? WHERE member_id = ?", status, memberId);
        if (changed == 0) {
            throw new ApiException(404, "会员不存在");
        }
    }

    // ------------------------------------------------------------------ review
    public List<Map<String, Object>> listAdsForReview(String status) {
        String sql = "SELECT c.ad_id, c.member_id, c.created_by_account_id, c.ad_name, c.title, c.description, c.image_url, c.landing_url, c.target_category_code, c.billing_mode, c.bid, c.budget_total, c.budget_daily, c.start_time, c.end_time, c.audit_status, c.reject_reason, c.paused, c.created_at, m.member_name, (SELECT COALESCE(SUM(b.amount),0) FROM billing_record b WHERE b.ad_id=c.ad_id) AS spent_total FROM ad_campaign c LEFT JOIN member m ON c.member_id=m.member_id";
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            sql += " WHERE c.audit_status = ?";
            args.add(status);
        }
        sql += " ORDER BY c.created_at DESC";
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args.toArray());
        for (Map<String, Object> row : rows) {
            row.put("spent_today", sum("SELECT COALESCE(SUM(amount),0) FROM billing_record WHERE ad_id = ? AND stat_date = ?", row.get("ad_id"), LocalDate.now()));
            row.put("effective_status", effectiveStatus(row, true));
        }
        return rows;
    }

    @Transactional
    public void review(String adId, String adminId, String action, String reason) {
        String normalized = text(action, "审核动作").toUpperCase();
        if (!"APPROVE".equals(normalized) && !"REJECT".equals(normalized)) {
            throw new ApiException("审核动作只能是 APPROVE 或 REJECT");
        }
        List<Map<String, Object>> ads = jdbc.queryForList("SELECT audit_status FROM ad_campaign WHERE ad_id = ?", adId);
        if (ads.isEmpty()) {
            throw new ApiException(404, "广告不存在");
        }
        if (!"PENDING".equals(String.valueOf(ads.get(0).get("audit_status")))) {
            throw new ApiException("只能审核待审核状态的广告");
        }
        String newStatus = "APPROVE".equals(normalized) ? "APPROVED" : "REJECTED";
        if ("REJECT".equals(normalized) && (reason == null || reason.isBlank())) {
            throw new ApiException("驳回时必须填写原因");
        }
        jdbc.update("UPDATE ad_campaign SET audit_status = ?, reject_reason = ?, reviewed_by = ?, reviewed_at = ?, updated_at = ? WHERE ad_id = ?",
                newStatus, "REJECT".equals(normalized) ? reason.trim() : null, adminId, TimeUtils.now(), TimeUtils.now(), adId);
        jdbc.update("INSERT INTO ad_review(review_id, ad_id, admin_id, action, reason, reviewed_at) VALUES (?, ?, ?, ?, ?, ?)",
                Ids.next("rev"), adId, adminId, normalized, reason == null ? null : reason.trim(), TimeUtils.now());
    }

    // ------------------------------------------------------------------ interest
    public List<Map<String, Object>> listInterests(String uid, String categoryCode) {
        StringBuilder sql = new StringBuilder("SELECT ui.uid, ui.category_code, c.category_name, ui.score, ui.update_source, ui.updated_at FROM user_interest ui LEFT JOIN category c ON ui.category_code = c.category_code WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (uid != null && !uid.isBlank()) {
            sql.append(" AND ui.uid = ?");
            args.add(uid.trim());
        }
        if (categoryCode != null && !categoryCode.isBlank()) {
            sql.append(" AND ui.category_code = ?");
            args.add(categoryCode.trim().toUpperCase());
        }
        sql.append(" ORDER BY ui.updated_at DESC, ui.uid, ui.score DESC");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    // ------------------------------------------------------------------ advertiser
    public List<Map<String, Object>> advertiserAds(String memberId) {
        List<Map<String, Object>> ads = jdbc.queryForList("SELECT c.* FROM ad_campaign c WHERE c.member_id = ? ORDER BY c.created_at DESC", memberId);
        for (Map<String, Object> ad : ads) {
            decorateAd(ad);
        }
        return ads;
    }

    public Map<String, Object> advertiserStats(String memberId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ad_total", jdbc.queryForObject("SELECT COUNT(*) FROM ad_campaign WHERE member_id = ?", Integer.class, memberId));
        data.put("ad_pending", jdbc.queryForObject("SELECT COUNT(*) FROM ad_campaign WHERE member_id = ? AND audit_status = 'PENDING'", Integer.class, memberId));
        data.put("ad_serving", jdbc.queryForObject("SELECT COUNT(*) FROM ad_campaign WHERE member_id = ? AND audit_status = 'APPROVED' AND paused = 0", Integer.class, memberId));
        data.put("impressions", jdbc.queryForObject("SELECT COUNT(*) FROM ad_event e JOIN ad_campaign c ON e.ad_id = c.ad_id WHERE c.member_id = ? AND e.valid = 1 AND e.event_type = 'IMPRESSION'", Integer.class, memberId));
        data.put("clicks", jdbc.queryForObject("SELECT COUNT(*) FROM ad_event e JOIN ad_campaign c ON e.ad_id = c.ad_id WHERE c.member_id = ? AND e.valid = 1 AND e.event_type = 'CLICK'", Integer.class, memberId));
        data.put("spend", jdbc.queryForObject("SELECT COALESCE(SUM(b.amount),0) FROM billing_record b JOIN ad_campaign c ON b.ad_id = c.ad_id WHERE c.member_id = ?", BigDecimal.class, memberId));
        data.put("spend_today", jdbc.queryForObject("SELECT COALESCE(SUM(b.amount),0) FROM billing_record b JOIN ad_campaign c ON b.ad_id = c.ad_id WHERE c.member_id = ? AND b.stat_date = ?", BigDecimal.class, memberId, LocalDate.now()));
        data.put("total_budget", jdbc.queryForObject("SELECT COALESCE(SUM(budget_total),0) FROM ad_campaign WHERE member_id = ?", BigDecimal.class, memberId));
        return data;
    }

    public List<Map<String, Object>> advertiserTrend(String memberId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", day.toString());
            row.put("spend", jdbc.queryForObject("SELECT COALESCE(SUM(b.amount),0) FROM billing_record b JOIN ad_campaign c ON b.ad_id = c.ad_id WHERE c.member_id = ? AND b.stat_date = ?", BigDecimal.class, memberId, day));
            row.put("impressions", count("SELECT COUNT(*) FROM ad_event e JOIN ad_campaign c ON e.ad_id = c.ad_id WHERE c.member_id = ? AND e.valid = 1 AND e.event_type = 'IMPRESSION' AND DATE(e.received_at) = ?", memberId, day));
            row.put("clicks", count("SELECT COUNT(*) FROM ad_event e JOIN ad_campaign c ON e.ad_id = c.ad_id WHERE c.member_id = ? AND e.valid = 1 AND e.event_type = 'CLICK' AND DATE(e.received_at) = ?", memberId, day));
            rows.add(row);
        }
        return rows;
    }

    public Map<String, Object> advertiserUserData(String memberId) {
        Map<String, Object> data = new LinkedHashMap<>();
        LocalDate today = LocalDate.now();

        Map<String, Object> todayData = new LinkedHashMap<>();
        todayData.put("views", count("SELECT COUNT(*) FROM behavior_event WHERE source_member_id = ? AND event_type = 'VIEW_PRODUCT' AND DATE(COALESCE(occurred_at, received_at)) = ?", memberId, today));
        todayData.put("clicks", count("SELECT COUNT(*) FROM behavior_event WHERE source_member_id = ? AND event_type = 'CLICK_PRODUCT' AND DATE(COALESCE(occurred_at, received_at)) = ?", memberId, today));
        todayData.put("searches", count("SELECT COUNT(*) FROM behavior_event WHERE source_member_id = ? AND event_type = 'SEARCH' AND DATE(COALESCE(occurred_at, received_at)) = ?", memberId, today));
        data.put("today", todayData);

        data.put("total_views", count("SELECT COUNT(*) FROM behavior_event WHERE source_member_id = ? AND event_type = 'VIEW_PRODUCT'", memberId));
        data.put("total_clicks", count("SELECT COUNT(*) FROM behavior_event WHERE source_member_id = ? AND event_type = 'CLICK_PRODUCT'", memberId));
        data.put("total_searches", count("SELECT COUNT(*) FROM behavior_event WHERE source_member_id = ? AND event_type = 'SEARCH'", memberId));
        data.put("behavior_counts", jdbc.queryForList(
                "SELECT event_type, COUNT(*) AS event_count FROM behavior_event WHERE source_member_id = ? GROUP BY event_type ORDER BY event_count DESC", memberId));

        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", day.toString());
            row.put("views", count("SELECT COUNT(*) FROM behavior_event WHERE source_member_id = ? AND event_type = 'VIEW_PRODUCT' AND DATE(COALESCE(occurred_at, received_at)) = ?", memberId, day));
            row.put("clicks", count("SELECT COUNT(*) FROM behavior_event WHERE source_member_id = ? AND event_type = 'CLICK_PRODUCT' AND DATE(COALESCE(occurred_at, received_at)) = ?", memberId, day));
            row.put("searches", count("SELECT COUNT(*) FROM behavior_event WHERE source_member_id = ? AND event_type = 'SEARCH' AND DATE(COALESCE(occurred_at, received_at)) = ?", memberId, day));
            trend.add(row);
        }
        data.put("trend", trend);
        return data;
    }

    public String advertiserAccountId(String memberId) {
        List<String> accounts = jdbc.queryForList("SELECT account_id FROM b_end_account WHERE member_id = ? AND role = 'ADVERTISER' ORDER BY created_at LIMIT 1", String.class, memberId);
        return accounts.isEmpty() ? "member_api" : accounts.get(0);
    }

    @Transactional
    public Map<String, Object> createAd(String memberId, String accountId, Map<String, Object> body, boolean submit) {
        AdInput input = parseAdInput(body);
        String adId = Ids.next("ad");
        String status = submit ? "PENDING" : "DRAFT";
        jdbc.update("INSERT INTO ad_campaign(ad_id, member_id, created_by_account_id, ad_name, title, description, image_url, landing_url, target_category_code, billing_mode, bid, budget_total, budget_daily, start_time, end_time, audit_status, reject_reason, paused, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, 0, ?, ?)",
                adId, memberId, accountId, input.adName, input.title, input.description, input.imageUrl, input.landingUrl,
                input.category, input.mode, input.bid, input.totalBudget, input.dailyBudget, input.start, input.end, status, TimeUtils.now(), TimeUtils.now());
        return findAd(adId);
    }

    public Map<String, Object> updateAd(String adId, String memberId, Map<String, Object> body) {
        Map<String, Object> existing = findAd(adId);
        if (existing == null || !memberId.equals(String.valueOf(existing.get("member_id")))) {
            throw new ApiException(404, "广告不存在或无权操作");
        }
        String status = String.valueOf(existing.get("audit_status"));
        if (!"DRAFT".equals(status) && !"REJECTED".equals(status)) {
            throw new ApiException("只有草稿或被驳回的广告可以编辑");
        }
        AdInput input = parseAdInput(body, toLocalDateTime(existing.get("start_time")));
        jdbc.update("UPDATE ad_campaign SET ad_name = ?, title = ?, description = ?, image_url = ?, landing_url = ?, target_category_code = ?, billing_mode = ?, bid = ?, budget_total = ?, budget_daily = ?, start_time = ?, end_time = ?, audit_status = 'DRAFT', reject_reason = NULL, paused = 0, updated_at = ? WHERE ad_id = ?",
                input.adName, input.title, input.description, input.imageUrl, input.landingUrl,
                input.category, input.mode, input.bid, input.totalBudget, input.dailyBudget, input.start, input.end, TimeUtils.now(), adId);
        return findAd(adId);
    }

    public void submitAd(String adId, String memberId) {
        Map<String, Object> ad = findAd(adId);
        if (ad == null || !memberId.equals(String.valueOf(ad.get("member_id")))) {
            throw new ApiException(404, "广告不存在或无权操作");
        }
        String status = String.valueOf(ad.get("audit_status"));
        if (!"DRAFT".equals(status) && !"REJECTED".equals(status)) {
            throw new ApiException("只有草稿或被驳回的广告可以提交审核");
        }
        jdbc.update("UPDATE ad_campaign SET audit_status = 'PENDING', reject_reason = NULL, updated_at = ? WHERE ad_id = ?", TimeUtils.now(), adId);
    }

    public void pauseAd(String adId, String memberId, boolean paused) {
        Map<String, Object> ad = findAd(adId);
        if (ad == null || !memberId.equals(String.valueOf(ad.get("member_id")))) {
            throw new ApiException(404, "广告不存在或无权操作");
        }
        if (!"APPROVED".equals(String.valueOf(ad.get("audit_status")))) {
            throw new ApiException("只有审核通过的广告可以暂停或恢复");
        }
        jdbc.update("UPDATE ad_campaign SET paused = ?, updated_at = ? WHERE ad_id = ?", paused ? 1 : 0, TimeUtils.now(), adId);
    }

    @Transactional
    public void deleteDraft(String adId, String memberId) {
        Map<String, Object> ad = findAd(adId);
        if (ad == null || !memberId.equals(String.valueOf(ad.get("member_id")))) {
            throw new ApiException(404, "广告不存在或无权操作");
        }
        if (!"DRAFT".equals(String.valueOf(ad.get("audit_status")))) {
            throw new ApiException("只有草稿箱中的广告可以取消");
        }
        jdbc.update("DELETE FROM ad_campaign WHERE ad_id = ? AND member_id = ?", adId, memberId);
    }

    // ------------------------------------------------------------------ publisher
    public Map<String, Object> publisherStats(String memberId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("impressions", jdbc.queryForObject("SELECT COUNT(*) FROM ad_event WHERE media_member_id = ? AND valid = 1 AND event_type = 'IMPRESSION'", Integer.class, memberId));
        data.put("clicks", jdbc.queryForObject("SELECT COUNT(*) FROM ad_event WHERE media_member_id = ? AND valid = 1 AND event_type = 'CLICK'", Integer.class, memberId));
        data.put("gross", jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM billing_record WHERE media_member_id = ?", BigDecimal.class, memberId));
        data.put("income", jdbc.queryForObject("SELECT COALESCE(SUM(media_income),0) FROM billing_record WHERE media_member_id = ?", BigDecimal.class, memberId));
        data.put("commission", jdbc.queryForObject("SELECT COALESCE(SUM(platform_commission),0) FROM billing_record WHERE media_member_id = ?", BigDecimal.class, memberId));
        data.put("slots", publisherSlots(memberId));
        return data;
    }

    public List<Map<String, Object>> publisherSettlements(String memberId) {
        return jdbc.queryForList("SELECT statement_id, period_start, period_end, impression_count, click_count, gross_amount, commission_amount, net_amount, status, generated_at, confirmed_at FROM settlement_statement WHERE media_member_id = ? ORDER BY period_start DESC", memberId);
    }

    public List<Map<String, Object>> publisherTrend(String memberId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", day.toString());
            row.put("impressions", count("SELECT COUNT(*) FROM ad_event WHERE media_member_id = ? AND valid = 1 AND event_type = 'IMPRESSION' AND DATE(received_at) = ?", memberId, day));
            row.put("clicks", count("SELECT COUNT(*) FROM ad_event WHERE media_member_id = ? AND valid = 1 AND event_type = 'CLICK' AND DATE(received_at) = ?", memberId, day));
            row.put("gross", jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM billing_record WHERE media_member_id = ? AND stat_date = ?", BigDecimal.class, memberId, day));
            row.put("income", jdbc.queryForObject("SELECT COALESCE(SUM(media_income),0) FROM billing_record WHERE media_member_id = ? AND stat_date = ?", BigDecimal.class, memberId, day));
            rows.add(row);
        }
        return rows;
    }

    public List<Map<String, Object>> publisherSlots(String memberId) {
        return jdbc.queryForList("SELECT slot_id, slot_name, position_code, ad_format, width, height, status, updated_at FROM media_slot WHERE media_member_id = ? ORDER BY slot_name, slot_id", memberId);
    }

    @Transactional
    public Map<String, Object> createSlot(String memberId, Map<String, Object> body) {
        String name = text(body.get("slot_name"), "广告位名称");
        String position = optional(body.get("position_code"));
        String format = optional(body.get("ad_format"));
        format = format == null ? "IMAGE_TEXT" : format.toUpperCase();
        Integer width = optionalInt(body.get("width"), "宽度");
        Integer height = optionalInt(body.get("height"), "高度");
        String status = normalizeSlotStatus(optional(body.get("status")), "ENABLED");
        String slotId = Ids.next("sl");
        jdbc.update("INSERT INTO media_slot(slot_id, media_member_id, slot_name, position_code, ad_format, width, height, status, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                slotId, memberId, name, position, format, width, height, status, TimeUtils.now());
        return findSlot(memberId, slotId);
    }

    @Transactional
    public Map<String, Object> updateSlot(String memberId, String slotId, Map<String, Object> body) {
        Map<String, Object> existing = findSlot(memberId, slotId);
        if (existing == null) {
            throw new ApiException(404, "广告位不存在或无权操作");
        }
        String name = optional(body.get("slot_name"));
        if (name == null) {
            name = String.valueOf(existing.get("slot_name"));
        }
        String position = body.containsKey("position_code") ? optional(body.get("position_code")) : optional(existing.get("position_code"));
        String format = optional(body.get("ad_format"));
        format = format == null ? String.valueOf(existing.get("ad_format")) : format.toUpperCase();
        Integer width = body.containsKey("width") ? optionalInt(body.get("width"), "宽度") : toInteger(existing.get("width"), "宽度");
        Integer height = body.containsKey("height") ? optionalInt(body.get("height"), "高度") : toInteger(existing.get("height"), "高度");
        String status = normalizeSlotStatus(optional(body.get("status")), String.valueOf(existing.get("status")));
        jdbc.update("UPDATE media_slot SET slot_name = ?, position_code = ?, ad_format = ?, width = ?, height = ?, status = ?, updated_at = ? WHERE slot_id = ? AND media_member_id = ?",
                name, position, format, width, height, status, TimeUtils.now(), slotId, memberId);
        return findSlot(memberId, slotId);
    }

    @Transactional
    public void setSlotStatus(String memberId, String slotId, String status) {
        String normalized = normalizeSlotStatus(status, null);
        if (normalized == null) {
            throw new ApiException("广告位状态只能是 ENABLED 或 DISABLED");
        }
        int changed = jdbc.update("UPDATE media_slot SET status = ?, updated_at = ? WHERE slot_id = ? AND media_member_id = ?",
                normalized, TimeUtils.now(), slotId, memberId);
        if (changed == 0) {
            throw new ApiException(404, "广告位不存在或无权操作");
        }
    }

    @Transactional
    public void deleteSlot(String memberId, String slotId) {
        int changed = jdbc.update("DELETE FROM media_slot WHERE slot_id = ? AND media_member_id = ?", slotId, memberId);
        if (changed == 0) {
            throw new ApiException(404, "广告位不存在或无权操作");
        }
    }

    private Map<String, Object> findSlot(String memberId, String slotId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT slot_id, slot_name, position_code, ad_format, width, height, status, updated_at FROM media_slot WHERE slot_id = ? AND media_member_id = ?", slotId, memberId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static String normalizeSlotStatus(String status, String fallback) {
        if (status == null || status.isBlank()) {
            return fallback;
        }
        String normalized = status.trim().toUpperCase();
        if (!"ENABLED".equals(normalized) && !"DISABLED".equals(normalized)) {
            throw new ApiException("广告位状态只能是 ENABLED 或 DISABLED");
        }
        return normalized;
    }

    private static Integer optionalInt(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return toInteger(value, label);
    }

    private static Integer toInteger(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        try {
            int number = Integer.parseInt(String.valueOf(value).trim());
            if (number <= 0) {
                throw new ApiException(label + "必须大于 0");
            }
            return number;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(label + "格式不正确");
        }
    }

    // ------------------------------------------------------------------ platform
    public Map<String, Object> platformStats() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("members", jdbc.queryForObject("SELECT COUNT(*) FROM member", Integer.class));
        data.put("members_active", jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE status = 'ACTIVE'", Integer.class));
        data.put("ads", jdbc.queryForObject("SELECT COUNT(*) FROM ad_campaign", Integer.class));
        data.put("ads_pending", jdbc.queryForObject("SELECT COUNT(*) FROM ad_campaign WHERE audit_status = 'PENDING'", Integer.class));
        data.put("impressions", jdbc.queryForObject("SELECT COUNT(*) FROM ad_event WHERE valid = 1 AND event_type = 'IMPRESSION'", Integer.class));
        data.put("clicks", jdbc.queryForObject("SELECT COUNT(*) FROM ad_event WHERE valid = 1 AND event_type = 'CLICK'", Integer.class));
        data.put("gross", jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM billing_record", BigDecimal.class));
        data.put("commission", jdbc.queryForObject("SELECT COALESCE(SUM(platform_commission),0) FROM billing_record", BigDecimal.class));
        data.put("media_payable", jdbc.queryForObject("SELECT COALESCE(SUM(media_income),0) FROM billing_record", BigDecimal.class));
        return data;
    }

    @Transactional
    public List<Map<String, Object>> generateSettlements(LocalDate date) {
        LocalDate target = date == null ? LocalDate.now().minusDays(1) : date;
        if (target.isAfter(LocalDate.now())) {
            throw new ApiException("不能生成未来日期的结算单");
        }
        List<Map<String, Object>> summary = jdbc.queryForList("SELECT media_member_id, SUM(amount) AS gross_amount, SUM(platform_commission) AS commission_amount, SUM(media_income) AS net_amount FROM billing_record WHERE stat_date = ? AND settlement_id IS NULL GROUP BY media_member_id", target);
        List<Map<String, Object>> generated = new ArrayList<>();
        for (Map<String, Object> row : summary) {
            String mediaId = String.valueOf(row.get("media_member_id"));
            String statementId = Ids.next("st");
            int impressions = count("SELECT COUNT(*) FROM ad_event WHERE media_member_id = ? AND valid = 1 AND event_type = 'IMPRESSION' AND DATE(received_at) = ?", mediaId, target);
            int clicks = count("SELECT COUNT(*) FROM ad_event WHERE media_member_id = ? AND valid = 1 AND event_type = 'CLICK' AND DATE(received_at) = ?", mediaId, target);
            BigDecimal gross = money(row.get("gross_amount"));
            BigDecimal commission = money(row.get("commission_amount"));
            BigDecimal net = money(row.get("net_amount"));
            jdbc.update("INSERT IGNORE INTO settlement_statement(statement_id, media_member_id, period_start, period_end, impression_count, click_count, gross_amount, commission_amount, net_amount, status, generated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'GENERATED', ?)",
                    statementId, mediaId, target, target, impressions, clicks, gross, commission, net, TimeUtils.now());
            // If the insert was ignored because a statement exists, this update still links any leftover bills to that statement.
            List<Map<String, Object>> statement = jdbc.queryForList("SELECT statement_id FROM settlement_statement WHERE media_member_id = ? AND period_start = ? AND period_end = ?", mediaId, target, target);
            if (!statement.isEmpty()) {
                String realId = String.valueOf(statement.get(0).get("statement_id"));
                jdbc.update("UPDATE billing_record SET settlement_id = ? WHERE media_member_id = ? AND stat_date = ? AND settlement_id IS NULL", realId, mediaId, target);
                generated.add(statement.get(0));
            }
        }
        return generated;
    }

    public List<Map<String, Object>> listSettlements(String mediaId) {
        String sql = "SELECT s.*, m.member_name FROM settlement_statement s LEFT JOIN member m ON s.media_member_id = m.member_id";
        if (mediaId != null && !mediaId.isBlank()) {
            return jdbc.queryForList(sql + " WHERE s.media_member_id = ? ORDER BY s.period_start DESC", mediaId);
        }
        return jdbc.queryForList(sql + " ORDER BY s.period_start DESC");
    }

    public void confirmSettlement(String statementId) {
        int changed = jdbc.update("UPDATE settlement_statement SET status = 'CONFIRMED', confirmed_at = ? WHERE statement_id = ?", TimeUtils.now(), statementId);
        if (changed == 0) {
            throw new ApiException(404, "结算单不存在");
        }
    }

    // ------------------------------------------------------------------ cross-platform features
    public Map<String, Object> userPath(String rawPhone) {
        String phone = rawPhone == null ? "" : rawPhone.trim();
        if (!phone.matches("\\d{6}")) {
            throw new ApiException("请输入正确的 6 位手机号");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("phone", phone);

        data.put("interests", jdbc.queryForList(
                "SELECT ui.uid, ui.category_code, c.category_name, ui.score, ui.update_source, ui.updated_at FROM user_interest ui LEFT JOIN category c ON ui.category_code = c.category_code WHERE ui.uid = ? ORDER BY ui.score DESC, ui.updated_at DESC",
                phone));
        data.put("behavior_counts", jdbc.queryForList(
                "SELECT b.event_type, COUNT(*) AS event_count FROM behavior_event b JOIN member m ON b.source_member_id = m.member_id WHERE b.uid = ? AND m.member_type = 'ECOMMERCE' GROUP BY b.event_type ORDER BY event_count DESC",
                phone));

        Map<String, Object> ad = new LinkedHashMap<>();
        ad.put("requests", count("SELECT COUNT(*) FROM ad_request WHERE uid = ?", phone));
        ad.put("matched_requests", count("SELECT COUNT(*) FROM ad_request WHERE uid = ? AND result_code = 'OK'", phone));
        ad.put("impressions", count("SELECT COUNT(*) FROM ad_event WHERE uid = ? AND valid = 1 AND event_type = 'IMPRESSION'", phone));
        ad.put("clicks", count("SELECT COUNT(*) FROM ad_event WHERE uid = ? AND valid = 1 AND event_type = 'CLICK'", phone));
        ad.put("spend", sum("SELECT COALESCE(SUM(amount), 0) FROM billing_record WHERE uid = ?", phone));
        data.put("ad", ad);

        List<Map<String, Object>> timeline = new ArrayList<>();

        List<Map<String, Object>> behaviorRows = jdbc.queryForList(
                "SELECT DATE_FORMAT(COALESCE(b.occurred_at, b.received_at), '%Y-%m-%d %H:%i:%s') AS event_time, b.event_type, b.product_id, b.category_code, c.category_name, m.member_id, m.member_type, m.member_name FROM behavior_event b JOIN member m ON b.source_member_id = m.member_id LEFT JOIN category c ON b.category_code = c.category_code WHERE b.uid = ? AND m.member_type = 'ECOMMERCE' ORDER BY COALESCE(b.occurred_at, b.received_at) DESC LIMIT 100",
                phone);
        for (Map<String, Object> row : behaviorRows) {
            List<String> details = new ArrayList<>();
            if (row.get("category_name") != null) {
                details.add(String.valueOf(row.get("category_name")));
            }
            timeline.add(timelineEntry(row.get("event_time"), platformLabel(row), "ECOMMERCE", "behavior",
                    behaviorLabel(String.valueOf(row.get("event_type"))), String.join(" · ", details)));
        }

        List<Map<String, Object>> requestRows = jdbc.queryForList(
                "SELECT DATE_FORMAT(r.requested_at, '%Y-%m-%d %H:%i:%s') AS event_time, r.result_code, r.ad_id, c.title, m.member_id, m.member_type, m.member_name FROM ad_request r LEFT JOIN member m ON r.media_member_id = m.member_id LEFT JOIN ad_campaign c ON r.ad_id = c.ad_id WHERE r.uid = ? ORDER BY r.requested_at DESC LIMIT 100",
                phone);
        for (Map<String, Object> row : requestRows) {
            boolean matched = "OK".equals(String.valueOf(row.get("result_code")));
            String detail = matched ? "匹配到广告：" + (row.get("title") == null ? "已下架广告" : row.get("title")) : "暂无匹配广告";
            timeline.add(timelineEntry(row.get("event_time"), platformLabel(row), "MEDIA", "request", "广告请求", detail));
        }

        List<Map<String, Object>> eventRows = jdbc.queryForList(
                "SELECT DATE_FORMAT(COALESCE(e.occurred_at, e.received_at), '%Y-%m-%d %H:%i:%s') AS event_time, e.event_type, e.ad_id, c.title, m.member_id, m.member_type, m.member_name FROM ad_event e LEFT JOIN member m ON e.media_member_id = m.member_id LEFT JOIN ad_campaign c ON e.ad_id = c.ad_id WHERE e.uid = ? AND e.valid = 1 ORDER BY COALESCE(e.occurred_at, e.received_at) DESC LIMIT 100",
                phone);
        for (Map<String, Object> row : eventRows) {
            boolean impression = "IMPRESSION".equals(String.valueOf(row.get("event_type")));
            timeline.add(timelineEntry(row.get("event_time"), platformLabel(row), "MEDIA", impression ? "impression" : "click",
                    impression ? "广告曝光" : "广告点击", row.get("title") == null ? "" : String.valueOf(row.get("title"))));
        }

        List<Map<String, Object>> billingRows = jdbc.queryForList(
                "SELECT DATE_FORMAT(b.created_at, '%Y-%m-%d %H:%i:%s') AS event_time, b.amount, b.billing_mode, b.ad_id, c.title, m.member_id, m.member_type, m.member_name FROM billing_record b LEFT JOIN member m ON b.media_member_id = m.member_id LEFT JOIN ad_campaign c ON b.ad_id = c.ad_id WHERE b.uid = ? ORDER BY b.created_at DESC LIMIT 100",
                phone);
        for (Map<String, Object> row : billingRows) {
            String title = row.get("title") == null ? "广告" : String.valueOf(row.get("title"));
            String detail = title + " · " + row.get("billing_mode") + " · ¥" + money(row.get("amount")).setScale(2, RoundingMode.HALF_UP).toPlainString();
            timeline.add(timelineEntry(row.get("event_time"), platformLabel(row), "MEDIA", "billing", "广告计费", detail));
        }

        timeline.sort(Comparator.comparing((Map<String, Object> entry) -> String.valueOf(entry.get("time"))).reversed());
        if (timeline.size() > 200) {
            timeline = new ArrayList<>(timeline.subList(0, 200));
        }
        data.put("timeline", timeline);
        return data;
    }

    public Map<String, Object> adDiagnosis() {
        LocalDateTime now = TimeUtils.now();
        Map<String, Object> data = new LinkedHashMap<>();

        List<Map<String, Object>> categories = jdbc.queryForList(
                "SELECT c.category_code, c.category_name, "
                        + "(SELECT COALESCE(SUM(ui.score), 0) FROM user_interest ui WHERE ui.category_code = c.category_code) AS demand, "
                        + "(SELECT COUNT(*) FROM ad_campaign a WHERE a.target_category_code = c.category_code AND a.audit_status = 'APPROVED' AND a.paused = 0 AND a.start_time <= ? AND a.end_time >= ?) AS active_ads, "
                        + "(SELECT COALESCE(SUM(b.amount), 0) FROM billing_record b JOIN ad_campaign a ON b.ad_id = a.ad_id WHERE a.target_category_code = c.category_code) AS spend "
                        + "FROM category c WHERE c.enabled = 1 ORDER BY c.sort_no",
                now, now);
        data.put("categories", categories);

        List<Map<String, Object>> media = jdbc.queryForList(
                "SELECT m.member_id, m.member_name, "
                        + "(SELECT COUNT(*) FROM ad_request r WHERE r.media_member_id = m.member_id) AS requests, "
                        + "(SELECT COUNT(*) FROM ad_event e WHERE e.media_member_id = m.member_id AND e.valid = 1 AND e.event_type = 'IMPRESSION') AS impressions, "
                        + "(SELECT COUNT(*) FROM ad_event e WHERE e.media_member_id = m.member_id AND e.valid = 1 AND e.event_type = 'CLICK') AS clicks, "
                        + "(SELECT COALESCE(SUM(b.amount), 0) FROM billing_record b WHERE b.media_member_id = m.member_id) AS gross, "
                        + "(SELECT COALESCE(SUM(b.media_income), 0) FROM billing_record b WHERE b.media_member_id = m.member_id) AS income "
                        + "FROM member m WHERE m.member_type = 'MEDIA' ORDER BY m.member_id");
        for (Map<String, Object> row : media) {
            long impressions = longValue(row.get("impressions"));
            long clicks = longValue(row.get("clicks"));
            BigDecimal ctr = impressions == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(clicks * 100.0 / impressions).setScale(2, RoundingMode.HALF_UP);
            row.put("ctr", ctr);
        }
        data.put("media", media);

        List<Map<String, Object>> topAds = jdbc.queryForList(
                "SELECT a.ad_id, a.ad_name, a.title, a.target_category_code, c.category_name, m.member_name, a.audit_status, a.paused, a.budget_total, "
                        + "(SELECT COALESCE(SUM(b.amount), 0) FROM billing_record b WHERE b.ad_id = a.ad_id) AS spend "
                        + "FROM ad_campaign a LEFT JOIN category c ON a.target_category_code = c.category_code LEFT JOIN member m ON a.member_id = m.member_id "
                        + "ORDER BY spend DESC LIMIT 10");
        data.put("top_ads", topAds);

        List<String> alerts = new ArrayList<>();
        List<String> recommendations = new ArrayList<>();

        int pending = count("SELECT COUNT(*) FROM ad_campaign WHERE audit_status = 'PENDING'");
        if (pending > 0) {
            alerts.add("当前有 " + pending + " 条广告待审核，请及时处理。");
        }
        for (Map<String, Object> category : categories) {
            long demand = longValue(category.get("demand"));
            long active = longValue(category.get("active_ads"));
            if (demand > 0 && active == 0) {
                alerts.add("类目「" + category.get("category_name") + "」兴趣需求为 " + demand + "，但当前没有在投广告，建议引导投放商补充投放。");
            }
        }
        Map<String, Object> highest = null;
        Map<String, Object> lowest = null;
        for (Map<String, Object> row : media) {
            if (longValue(row.get("impressions")) == 0) {
                continue;
            }
            if (highest == null || ((BigDecimal) row.get("ctr")).compareTo((BigDecimal) highest.get("ctr")) > 0) {
                highest = row;
            }
            if (lowest == null || ((BigDecimal) row.get("ctr")).compareTo((BigDecimal) lowest.get("ctr")) < 0) {
                lowest = row;
            }
        }
        if (highest != null && lowest != null && highest != lowest
                && ((BigDecimal) highest.get("ctr")).compareTo((BigDecimal) lowest.get("ctr")) > 0) {
            recommendations.add("「" + highest.get("member_name") + "」广告点击率 " + highest.get("ctr") + "% 高于「"
                    + lowest.get("member_name") + "」的 " + lowest.get("ctr") + "%，可优先在点击率更高的媒体增加曝光。");
        }
        for (Map<String, Object> ad : topAds) {
            BigDecimal budget = money(ad.get("budget_total"));
            BigDecimal spend = money(ad.get("spend"));
            if (budget.signum() <= 0 || spend.signum() <= 0) {
                continue;
            }
            BigDecimal ratio = spend.divide(budget, 4, RoundingMode.HALF_UP);
            String title = String.valueOf(ad.get("title"));
            if (ratio.compareTo(BigDecimal.ONE) >= 0) {
                alerts.add("广告「" + title + "」预算已耗尽，建议调整预算或暂停投放。");
            } else if (ratio.compareTo(new BigDecimal("0.8")) >= 0) {
                alerts.add("广告「" + title + "」已使用预算 " + ratio.multiply(new BigDecimal("100")).setScale(0, RoundingMode.HALF_UP) + "%，即将耗尽，建议提前追加预算。");
            }
        }
        data.put("alerts", alerts);
        data.put("recommendations", recommendations);
        data.put("generated_at", TimeUtils.format(now));
        return data;
    }

    private Map<String, Object> timelineEntry(Object time, String platform, String platformType, String kind, String label, String detail) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("time", time);
        entry.put("platform", platform);
        entry.put("platform_type", platformType);
        entry.put("kind", kind);
        entry.put("label", label);
        entry.put("detail", detail);
        return entry;
    }

    private String platformLabel(Map<String, Object> row) {
        String memberId = row.get("member_id") == null ? "" : String.valueOf(row.get("member_id"));
        String memberType = row.get("member_type") == null ? "" : String.valueOf(row.get("member_type"));
        if ("ECOMMERCE".equals(memberType)) {
            return "电商";
        }
        if ("member_news".equals(memberId)) {
            return "新闻";
        }
        if ("member_video".equals(memberId)) {
            return "视频";
        }
        Object name = row.get("member_name");
        return name == null ? "媒体" : String.valueOf(name);
    }

    private String behaviorLabel(String type) {
        switch (type) {
            case "VIEW_PRODUCT": return "浏览商品";
            case "CLICK_PRODUCT": return "点击商品";
            case "SEARCH": return "搜索商品";
            case "ADD_CART": return "加入购物车";
            case "PLACE_ORDER": return "提交订单";
            default: return type;
        }
    }

    private long longValue(Object value) {
        return value == null ? 0L : new BigDecimal(String.valueOf(value)).longValue();
    }

    // ------------------------------------------------------------------ helpers
    public String shopBaseUrl() {
        return shopBaseUrl;
    }

    public String adBaseUrl() {
        return adBaseUrl;
    }

    public List<Map<String, Object>> categories() {
        return jdbc.queryForList("SELECT category_code, category_name FROM category WHERE enabled = 1 ORDER BY sort_no");
    }

    private void decorateAd(Map<String, Object> ad) {
        BigDecimal spent = sum("SELECT COALESCE(SUM(amount),0) FROM billing_record WHERE ad_id = ?", ad.get("ad_id"));
        BigDecimal today = sum("SELECT COALESCE(SUM(amount),0) FROM billing_record WHERE ad_id = ? AND stat_date = ?", ad.get("ad_id"), LocalDate.now());
        ad.put("spent_total", spent);
        ad.put("spent_today", today);
        ad.put("effective_status", effectiveStatus(ad, false));
    }

    private String effectiveStatus(Map<String, Object> ad, boolean alreadyDecorated) {
        String audit = String.valueOf(ad.get("audit_status"));
        if (!"APPROVED".equals(audit)) {
            return audit;
        }
        LocalDateTime now = TimeUtils.now();
        LocalDateTime start = toLocalDateTime(ad.get("start_time"));
        LocalDateTime end = toLocalDateTime(ad.get("end_time"));
        if (end != null && now.isAfter(end)) {
            return "ENDED";
        }
        if (Integer.parseInt(String.valueOf(ad.get("paused"))) == 1) {
            return "PAUSED";
        }
        if (start != null && now.isBefore(start)) {
            return "NOT_STARTED";
        }
        BigDecimal spent = alreadyDecorated ? money(ad.get("spent_total")) : sum("SELECT COALESCE(SUM(amount),0) FROM billing_record WHERE ad_id = ?", ad.get("ad_id"));
        if (spent.compareTo(new BigDecimal(String.valueOf(ad.get("budget_total")))) >= 0) {
            return "BUDGET_EXHAUSTED";
        }
        return "SERVING";
    }

    private LocalDateTime toLocalDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        try {
            return TimeUtils.parse(String.valueOf(value).replace("T", " ").substring(0, Math.min(19, String.valueOf(value).replace("T", " ").length())));
        } catch (Exception ex) {
            return null;
        }
    }

    private AdInput parseAdInput(Map<String, Object> body) {
        return parseAdInput(body, null);
    }

    private AdInput parseAdInput(Map<String, Object> body, LocalDateTime existingStart) {
        AdInput input = new AdInput();
        input.adName = text(body.get("ad_name"), "广告名称");
        input.title = text(body.get("title"), "广告标题");
        input.description = optional(body.get("description"));
        input.imageUrl = optional(body.get("image_url"));
        if (input.imageUrl == null) {
            input.imageUrl = adBaseUrl + "/assets/ad-default.svg";
        }
        input.landingUrl = text(body.get("landing_url"), "落地页");
        if (!input.landingUrl.startsWith(shopBaseUrl + "/")) {
            throw new ApiException("落地页必须是电商平台的商品详情页");
        }
        input.category = text(body.get("target_category_code"), "目标类目").toUpperCase();
        if (count("SELECT COUNT(*) FROM category WHERE category_code = ? AND enabled = 1", input.category) == 0) {
            throw new ApiException("目标类目不存在");
        }
        input.mode = text(body.get("billing_mode"), "计费方式").toUpperCase();
        if (!"CPM".equals(input.mode) && !"CPC".equals(input.mode)) {
            throw new ApiException("计费方式只能是 CPM 或 CPC");
        }
        input.bid = decimal(body.get("bid"), "出价");
        input.totalBudget = decimal(body.get("budget_total"), "总预算");
        input.dailyBudget = decimal(body.get("budget_daily"), "日预算");
        if (input.bid.signum() <= 0 || input.totalBudget.signum() <= 0 || input.dailyBudget.signum() <= 0) {
            throw new ApiException("出价和预算必须大于 0");
        }
        if (input.dailyBudget.compareTo(input.totalBudget) > 0) {
            throw new ApiException("日预算不能大于总预算");
        }
        input.start = TimeUtils.parse(text(body.get("start_time"), "开始时间"));
        input.end = TimeUtils.parse(text(body.get("end_time"), "结束时间"));
        LocalDateTime now = TimeUtils.now();
        // 新建广告时开始时间不得早于当前；编辑已经开始的旧广告时保留原开始时间不受此限制。
        if ((existingStart == null || !existingStart.isBefore(now)) && input.start.isBefore(now)) {
            throw new ApiException("开始时间不能早于当前时间");
        }
        if (!input.end.isAfter(input.start)) {
            throw new ApiException("结束时间必须晚于开始时间");
        }
        return input;
    }

    private Map<String, Object> findAd(String adId) {
        List<Map<String, Object>> ads = jdbc.queryForList("SELECT c.* FROM ad_campaign c WHERE c.ad_id = ?", adId);
        if (ads.isEmpty()) {
            return null;
        }
        decorateAd(ads.get(0));
        return ads.get(0);
    }

    private BigDecimal sum(String sql, Object... args) {
        BigDecimal value = jdbc.queryForObject(sql, BigDecimal.class, args);
        return value == null ? BigDecimal.ZERO : value;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private BigDecimal money(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(value));
    }

    private static String text(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }

    private static String optional(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
    }

    private static BigDecimal decimal(Object value, String label) {
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (Exception ex) {
            throw new ApiException(label + "格式不正确");
        }
    }

    private static class AdInput {
        String adName;
        String title;
        String description;
        String imageUrl;
        String landingUrl;
        String category;
        String mode;
        BigDecimal bid;
        BigDecimal totalBudget;
        BigDecimal dailyBudget;
        LocalDateTime start;
        LocalDateTime end;
    }
}
