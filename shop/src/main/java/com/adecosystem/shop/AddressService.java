package com.adecosystem.shop;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Service
public class AddressService {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^\\d{6}$");
    private static final String COLUMNS = "address_id, uid, receiver_name, receiver_phone, receiver_address, created_at, updated_at";

    private final JdbcTemplate jdbc;

    public AddressService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> list(String uid) {
        return jdbc.queryForList("SELECT " + COLUMNS + " FROM receiver_address WHERE uid = ? ORDER BY created_at DESC, address_id DESC", uid);
    }

    public Map<String, Object> requireOwned(String uid, String addressId) {
        if (addressId == null || addressId.isBlank()) {
            throw new ApiException("请选择收货信息");
        }
        try {
            return jdbc.queryForMap("SELECT " + COLUMNS + " FROM receiver_address WHERE uid = ? AND address_id = ?", uid, addressId.trim());
        } catch (EmptyResultDataAccessException ex) {
            throw new ApiException(404, "收货信息不存在，请重新选择");
        }
    }

    @Transactional
    public Map<String, Object> create(String uid, Map<String, Object> body) {
        String name = name(body.get("receiver_name"));
        String phone = phone(body.get("receiver_phone"));
        String address = address(body.get("receiver_address"));
        ensureUnique(uid, name, phone, address, null);
        String addressId = Ids.next("addr");
        try {
            jdbc.update("INSERT INTO receiver_address(address_id, uid, receiver_name, receiver_phone, receiver_address, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    addressId, uid, name, phone, address, TimeUtils.now(), TimeUtils.now());
        } catch (DuplicateKeyException ex) {
            throw duplicate();
        }
        return requireOwned(uid, addressId);
    }

    @Transactional
    public Map<String, Object> update(String uid, String addressId, Map<String, Object> body) {
        Map<String, Object> existing = requireOwned(uid, addressId);
        String name = body.containsKey("receiver_name") ? name(body.get("receiver_name")) : String.valueOf(existing.get("receiver_name"));
        String phone = body.containsKey("receiver_phone") ? phone(body.get("receiver_phone")) : String.valueOf(existing.get("receiver_phone"));
        String address = body.containsKey("receiver_address") ? address(body.get("receiver_address")) : String.valueOf(existing.get("receiver_address"));
        ensureUnique(uid, name, phone, address, addressId);
        try {
            jdbc.update("UPDATE receiver_address SET receiver_name = ?, receiver_phone = ?, receiver_address = ?, updated_at = ? WHERE uid = ? AND address_id = ?",
                    name, phone, address, TimeUtils.now(), uid, addressId);
        } catch (DuplicateKeyException ex) {
            throw duplicate();
        }
        return requireOwned(uid, addressId);
    }

    public void delete(String uid, String addressId) {
        if (addressId == null || addressId.isBlank()) {
            throw new ApiException("请选择收货信息");
        }
        int changed = jdbc.update("DELETE FROM receiver_address WHERE uid = ? AND address_id = ?", uid, addressId.trim());
        if (changed == 0) {
            throw new ApiException(404, "收货信息不存在");
        }
    }

    private void ensureUnique(String uid, String name, String phone, String address, String excludeId) {
        Integer count;
        if (excludeId == null) {
            count = jdbc.queryForObject("SELECT COUNT(*) FROM receiver_address WHERE uid = ? AND receiver_name = ? AND receiver_phone = ? AND receiver_address = ?",
                    Integer.class, uid, name, phone, address);
        } else {
            count = jdbc.queryForObject("SELECT COUNT(*) FROM receiver_address WHERE uid = ? AND receiver_name = ? AND receiver_phone = ? AND receiver_address = ? AND address_id <> ?",
                    Integer.class, uid, name, phone, address, excludeId);
        }
        if (count != null && count > 0) {
            throw duplicate();
        }
    }

    private static ApiException duplicate() {
        return new ApiException(409, "该收货信息已经存在，不能重复创建");
    }

    private static String name(Object value) {
        String text = clean(value, "收货人");
        if (text.length() > 50) {
            throw new ApiException("收货人不能超过 50 个字符");
        }
        return text;
    }

    private static String phone(Object value) {
        String text = clean(value, "联系电话");
        if (!PHONE_PATTERN.matcher(text).matches()) {
            throw new ApiException("请输入正确的 6 位联系电话");
        }
        return text;
    }

    private static String address(Object value) {
        String text = clean(value, "收货地址");
        if (text.length() > 255) {
            throw new ApiException("收货地址不能超过 255 个字符");
        }
        return text;
    }

    private static String clean(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim().replaceAll("\\s+", " ");
    }
}
