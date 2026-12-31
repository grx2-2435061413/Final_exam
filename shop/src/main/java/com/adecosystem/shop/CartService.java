package com.adecosystem.shop;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Service
public class CartService {

    private final JdbcTemplate jdbc;
    private final ProductService productService;

    public CartService(JdbcTemplate jdbc, ProductService productService) {
        this.jdbc = jdbc;
        this.productService = productService;
    }

    public List<Map<String, Object>> list(String uid) {
        return jdbc.queryForList("SELECT c.product_id, c.quantity, c.created_at, c.updated_at, p.name, p.category_code, p.price, p.stock, p.image_url, p.status, (p.price * c.quantity) AS subtotal "
                + "FROM cart_item c JOIN product p ON p.product_id = c.product_id WHERE c.uid = ? ORDER BY c.created_at DESC", uid);
    }

    public Map<String, Object> add(String uid, String productId, int quantity) {
        if (quantity < 1) {
            throw new ApiException("购买数量至少为 1");
        }
        Map<String, Object> product = productService.getOnSale(productId);
        int stock = Integer.parseInt(String.valueOf(product.get("stock")));
        int existing = existingQuantity(uid, productId);
        int next = existing + quantity;
        if (next > stock) {
            throw new ApiException("库存不足，当前库存 " + stock + " 件");
        }
        if (existing == 0) {
            jdbc.update("INSERT INTO cart_item(cart_item_id, uid, product_id, quantity, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)",
                    Ids.next("ci"), uid, productId, next, TimeUtils.now(), TimeUtils.now());
        } else {
            jdbc.update("UPDATE cart_item SET quantity = ?, updated_at = ? WHERE uid = ? AND product_id = ?", next, TimeUtils.now(), uid, productId);
        }
        return item(uid, productId);
    }

    public Map<String, Object> update(String uid, String productId, int quantity) {
        if (quantity < 1) {
            throw new ApiException("购买数量至少为 1");
        }
        Map<String, Object> product = productService.getOnSale(productId);
        int stock = Integer.parseInt(String.valueOf(product.get("stock")));
        if (quantity > stock) {
            throw new ApiException("库存不足，当前库存 " + stock + " 件");
        }
        int changed = jdbc.update("UPDATE cart_item SET quantity = ?, updated_at = ? WHERE uid = ? AND product_id = ?", quantity, TimeUtils.now(), uid, productId);
        if (changed == 0) {
            throw new ApiException(404, "购物车中没有该商品");
        }
        return item(uid, productId);
    }

    public void remove(String uid, String productId) {
        jdbc.update("DELETE FROM cart_item WHERE uid = ? AND product_id = ?", uid, productId);
    }

    public void removeAll(String uid, Collection<String> productIds) {
        for (String productId : productIds) {
            jdbc.update("DELETE FROM cart_item WHERE uid = ? AND product_id = ?", uid, productId);
        }
    }

    private int existingQuantity(String uid, String productId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT quantity FROM cart_item WHERE uid = ? AND product_id = ?", uid, productId);
        return rows.isEmpty() ? 0 : Integer.parseInt(String.valueOf(rows.get(0).get("quantity")));
    }

    private Map<String, Object> item(String uid, String productId) {
        try {
            return jdbc.queryForMap("SELECT c.product_id, c.quantity, p.name, p.category_code, p.price, p.stock, p.image_url, p.status, (p.price * c.quantity) AS subtotal "
                    + "FROM cart_item c JOIN product p ON p.product_id = c.product_id WHERE c.uid = ? AND c.product_id = ?", uid, productId);
        } catch (EmptyResultDataAccessException ex) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("product_id", productId);
            return data;
        }
    }
}
