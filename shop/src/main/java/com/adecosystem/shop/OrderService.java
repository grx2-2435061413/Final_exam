package com.adecosystem.shop;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Service
public class OrderService {

    private final JdbcTemplate jdbc;

    public OrderService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Map<String, Object> create(String uid, String productId, int quantity, String receiverName, String receiverPhone, String receiverAddress) {
        if (quantity < 1) {
            throw new ApiException("购买数量至少为 1");
        }
        if (receiverName == null || receiverName.isBlank() || receiverPhone == null || receiverPhone.isBlank() || receiverAddress == null || receiverAddress.isBlank()) {
            throw new ApiException("请填写收货人、电话和地址");
        }
        Map<String, Object> product;
        try {
            product = jdbc.queryForMap("SELECT product_id, name, category_code, price, stock, status FROM product WHERE product_id = ? FOR UPDATE", productId);
        } catch (EmptyResultDataAccessException ex) {
            throw new ApiException(404, "商品不存在");
        }
        if (!"ON_SALE".equals(String.valueOf(product.get("status")))) {
            throw new ApiException("商品已下架");
        }
        int stock = Integer.parseInt(String.valueOf(product.get("stock")));
        if (stock < quantity) {
            throw new ApiException("库存不足，当前库存 " + stock + " 件");
        }
        BigDecimal unitPrice = new BigDecimal(String.valueOf(product.get("price")));
        BigDecimal total = unitPrice.multiply(new BigDecimal(quantity));
        int changed = jdbc.update("UPDATE product SET stock = stock - ?, updated_at = ? WHERE product_id = ? AND stock >= ?", quantity, TimeUtils.now(), productId, quantity);
        if (changed == 0) {
            throw new ApiException("库存不足，请刷新后重试");
        }
        String orderId = Ids.next("o");
        jdbc.update("INSERT INTO orders(order_id, uid, total_amount, receiver_name, receiver_phone, receiver_address, status, created_at) VALUES (?, ?, ?, ?, ?, ?, 'PAID', ?)",
                orderId, uid, total, receiverName.trim(), receiverPhone.trim(), receiverAddress.trim(), TimeUtils.now());
        jdbc.update("INSERT INTO order_item(item_id, order_id, product_id, product_name_snapshot, category_code, unit_price, quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                Ids.next("i"), orderId, productId, product.get("name"), product.get("category_code"), unitPrice, quantity);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("order_id", orderId);
        result.put("total_amount", total);
        result.put("status", "PAID");
        result.put("product_id", productId);
        result.put("product_name", product.get("name"));
        result.put("category_code", product.get("category_code"));
        result.put("quantity", quantity);
        return result;
    }
}
