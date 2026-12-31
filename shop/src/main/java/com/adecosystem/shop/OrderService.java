package com.adecosystem.shop;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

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

    public record OrderLine(String productId, int quantity) {
    }

    @Transactional
    public Map<String, Object> create(String uid, List<OrderLine> lines, String receiverName, String receiverPhone, String receiverAddress) {
        if (lines == null || lines.isEmpty()) {
            throw new ApiException("请选择要购买的商品");
        }
        if (receiverName == null || receiverName.isBlank() || receiverPhone == null || receiverPhone.isBlank() || receiverAddress == null || receiverAddress.isBlank()) {
            throw new ApiException("请填写收货人、电话和地址");
        }
        TreeMap<String, Integer> merged = new TreeMap<>();
        for (OrderLine line : lines) {
            if (line.productId() == null || line.productId().isBlank()) {
                throw new ApiException("商品不能为空");
            }
            if (line.quantity() < 1) {
                throw new ApiException("购买数量至少为 1");
            }
            merged.merge(line.productId().trim(), line.quantity(), Integer::sum);
        }

        String orderId = Ids.next("o");
        BigDecimal total = BigDecimal.ZERO;
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : merged.entrySet()) {
            String productId = entry.getKey();
            int quantity = entry.getValue();
            Map<String, Object> product;
            try {
                product = jdbc.queryForMap("SELECT product_id, name, category_code, price, stock, status FROM product WHERE product_id = ? FOR UPDATE", productId);
            } catch (EmptyResultDataAccessException ex) {
                throw new ApiException(404, "商品不存在：" + productId);
            }
            if (!"ON_SALE".equals(String.valueOf(product.get("status")))) {
                throw new ApiException("商品已下架：" + product.get("name"));
            }
            int stock = Integer.parseInt(String.valueOf(product.get("stock")));
            if (stock < quantity) {
                throw new ApiException("库存不足：" + product.get("name") + "，当前库存 " + stock + " 件");
            }
            BigDecimal unitPrice = new BigDecimal(String.valueOf(product.get("price")));
            int changed = jdbc.update("UPDATE product SET stock = stock - ?, updated_at = ? WHERE product_id = ? AND stock >= ?", quantity, TimeUtils.now(), productId, quantity);
            if (changed == 0) {
                throw new ApiException("库存不足，请刷新后重试");
            }
            total = total.add(unitPrice.multiply(new BigDecimal(quantity)));
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("item_id", Ids.next("i"));
            item.put("product_id", productId);
            item.put("product_name_snapshot", product.get("name"));
            item.put("category_code", product.get("category_code"));
            item.put("unit_price", unitPrice);
            item.put("quantity", quantity);
            items.add(item);
        }

        jdbc.update("INSERT INTO orders(order_id, uid, total_amount, receiver_name, receiver_phone, receiver_address, status, created_at) VALUES (?, ?, ?, ?, ?, ?, 'PAID', ?)",
                orderId, uid, total, receiverName.trim(), receiverPhone.trim(), receiverAddress.trim(), TimeUtils.now());
        for (Map<String, Object> item : items) {
            jdbc.update("INSERT INTO order_item(item_id, order_id, product_id, product_name_snapshot, category_code, unit_price, quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    item.get("item_id"), orderId, item.get("product_id"), item.get("product_name_snapshot"), item.get("category_code"), item.get("unit_price"), item.get("quantity"));
            jdbc.update("DELETE FROM cart_item WHERE uid = ? AND product_id = ?", uid, item.get("product_id"));
        }
        return get(uid, orderId);
    }

    public List<Map<String, Object>> list(String uid) {
        List<Map<String, Object>> orders = jdbc.queryForList("SELECT order_id, uid, total_amount, receiver_name, receiver_phone, receiver_address, status, created_at, shipped_at FROM orders WHERE uid = ? ORDER BY created_at DESC", uid);
        for (Map<String, Object> order : orders) {
            attachItems(order);
        }
        return orders;
    }

    public List<Map<String, Object>> adminList(String startDate, String endDate, String phone) {
        StringBuilder sql = new StringBuilder("SELECT order_id, uid, total_amount, receiver_name, receiver_phone, receiver_address, status, created_at, shipped_at FROM orders WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (startDate != null && !startDate.isBlank()) {
            sql.append(" AND DATE(created_at) >= ?");
            params.add(startDate.trim());
        }
        if (endDate != null && !endDate.isBlank()) {
            sql.append(" AND DATE(created_at) <= ?");
            params.add(endDate.trim());
        }
        if (phone != null && !phone.isBlank()) {
            sql.append(" AND (uid LIKE ? OR receiver_phone LIKE ?)");
            params.add("%" + phone.trim() + "%");
            params.add("%" + phone.trim() + "%");
        }
        sql.append(" ORDER BY created_at DESC LIMIT 300");
        List<Map<String, Object>> orders = jdbc.queryForList(sql.toString(), params.toArray());
        for (Map<String, Object> order : orders) {
            attachItems(order);
        }
        return orders;
    }

    public Map<String, Object> get(String uid, String orderId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT order_id, uid, total_amount, receiver_name, receiver_phone, receiver_address, status, created_at, shipped_at FROM orders WHERE order_id = ? AND uid = ?", orderId, uid);
        if (rows.isEmpty()) {
            throw new ApiException(404, "订单不存在");
        }
        Map<String, Object> order = rows.get(0);
        attachItems(order);
        return order;
    }

    public Map<String, Object> ship(String orderId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT order_id, status FROM orders WHERE order_id = ?", orderId);
        if (rows.isEmpty()) {
            throw new ApiException(404, "订单不存在");
        }
        if (!"PAID".equals(String.valueOf(rows.get(0).get("status")))) {
            throw new ApiException("只有已支付的订单可以发货");
        }
        jdbc.update("UPDATE orders SET status = 'SHIPPED', shipped_at = ? WHERE order_id = ?", TimeUtils.now(), orderId);
        return jdbc.queryForMap("SELECT order_id, uid, total_amount, receiver_name, receiver_phone, receiver_address, status, created_at, shipped_at FROM orders WHERE order_id = ?", orderId);
    }

    private void attachItems(Map<String, Object> order) {
        List<Map<String, Object>> items = jdbc.queryForList("SELECT product_id, product_name_snapshot, category_code, unit_price, quantity, (unit_price * quantity) AS subtotal FROM order_item WHERE order_id = ?", order.get("order_id"));
        order.put("items", items);
    }
}
