package com.adecosystem.shop;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Service
public class ProductService {

    public static final Set<String> CATEGORIES = Set.of("FASHION", "DIGITAL", "HOME", "FOOD", "BOOKS", "SPORTS");
    public static final Map<String, String> CATEGORY_NAMES = Map.of(
            "FASHION", "服装", "DIGITAL", "数码", "HOME", "家居",
            "FOOD", "食品", "BOOKS", "图书", "SPORTS", "体育");

    private final JdbcTemplate jdbc;

    public ProductService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> listOnSale(String keyword, String category) {
        StringBuilder sql = new StringBuilder("SELECT product_id, name, category_code, price, stock, description, image_url, status, created_at, updated_at FROM product WHERE status = 'ON_SALE'");
        List<Object> params = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND name LIKE ?");
            params.add("%" + keyword.trim() + "%");
        }
        if (category != null && !category.isBlank()) {
            sql.append(" AND category_code = ?");
            params.add(category.trim());
        }
        sql.append(" ORDER BY CASE WHEN product_id = 'p_digital_headphone' THEN 0 ELSE 1 END, created_at DESC, product_id ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getOnSale(String productId) {
        Map<String, Object> product = get(productId);
        if (product == null || !"ON_SALE".equals(String.valueOf(product.get("status")))) {
            throw new ApiException(404, "商品不存在或已下架");
        }
        return product;
    }

    public Map<String, Object> get(String productId) {
        try {
            return jdbc.queryForMap("SELECT product_id, name, category_code, price, stock, description, image_url, status, created_at, updated_at FROM product WHERE product_id = ?", productId);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }

    public List<Map<String, Object>> listAll() {
        return jdbc.queryForList("SELECT product_id, name, category_code, price, stock, description, image_url, status, created_at, updated_at FROM product ORDER BY created_at DESC");
    }

    public Map<String, Object> create(Map<String, Object> body) {
        String name = str(body.get("name"), "商品名称");
        String category = category(body.get("category_code"));
        BigDecimal price = decimal(body.get("price"), "价格");
        int stock = integer(body.get("stock"), "库存");
        if (price.signum() < 0 || stock < 0) {
            throw new ApiException("价格和库存不能为负数");
        }
        String id = Ids.next("p");
        jdbc.update("INSERT INTO product(product_id, name, category_code, price, stock, description, image_url, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, name, category, price, stock, strOrNull(body.get("description")), strOrNull(body.get("image_url")), "ON_SALE", TimeUtils.now(), TimeUtils.now());
        return get(id);
    }

    public Map<String, Object> update(String productId, Map<String, Object> body) {
        Map<String, Object> existing = get(productId);
        if (existing == null) {
            throw new ApiException(404, "商品不存在");
        }
        String name = body.containsKey("name") ? str(body.get("name"), "商品名称") : String.valueOf(existing.get("name"));
        String category = body.containsKey("category_code") ? category(body.get("category_code")) : String.valueOf(existing.get("category_code"));
        BigDecimal price = body.containsKey("price") ? decimal(body.get("price"), "价格") : new BigDecimal(String.valueOf(existing.get("price")));
        int stock = body.containsKey("stock") ? integer(body.get("stock"), "库存") : Integer.parseInt(String.valueOf(existing.get("stock")));
        String status = body.containsKey("status") ? str(body.get("status"), "状态") : String.valueOf(existing.get("status"));
        if (!"ON_SALE".equals(status) && !"OFF_SHELF".equals(status)) {
            throw new ApiException("商品状态只能是 ON_SALE 或 OFF_SHELF");
        }
        jdbc.update("UPDATE product SET name = ?, category_code = ?, price = ?, stock = ?, description = ?, image_url = ?, status = ?, updated_at = ? WHERE product_id = ?",
                name, category, price, stock,
                body.containsKey("description") ? strOrNull(body.get("description")) : existing.get("description"),
                body.containsKey("image_url") ? strOrNull(body.get("image_url")) : existing.get("image_url"),
                status, TimeUtils.now(), productId);
        return get(productId);
    }

    private static String category(Object value) {
        String category = str(value, "商品类目").toUpperCase();
        if (!CATEGORIES.contains(category)) {
            throw new ApiException("商品类目不存在");
        }
        return category;
    }

    private static String str(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }

    private static String strOrNull(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
    }

    private static BigDecimal decimal(Object value, String label) {
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (Exception ex) {
            throw new ApiException(label + "格式不正确");
        }
    }

    private static int integer(Object value, String label) {
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception ex) {
            throw new ApiException(label + "格式不正确");
        }
    }
}
