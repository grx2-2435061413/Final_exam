package com.adecosystem.shop;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;

@RestController
@RequestMapping("/api")
public class ShopApiController {

    private final ProductService productService;
    private final OrderService orderService;
    private final BehaviorService behaviorService;
    private final JdbcTemplate jdbc;

    public ShopApiController(ProductService productService, OrderService orderService, BehaviorService behaviorService, JdbcTemplate jdbc) {
        this.productService = productService;
        this.orderService = orderService;
        this.behaviorService = behaviorService;
        this.jdbc = jdbc;
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uid", Auth.uid(session));
        data.put("nickname", Auth.nickname(session));
        return data;
    }

    @GetMapping("/products")
    public List<Map<String, Object>> products(@RequestParam(value = "keyword", required = false) String keyword,
                                              @RequestParam(value = "category", required = false) String category) {
        return productService.listOnSale(keyword, category);
    }

    @GetMapping("/products/{id}")
    public Map<String, Object> product(@PathVariable("id") String id, HttpSession session) {
        Map<String, Object> product = productService.getOnSale(id);
        behaviorService.record(Auth.uid(session), "VIEW_PRODUCT", id, String.valueOf(product.get("category_code")));
        return product;
    }

    @PostMapping("/orders")
    public Map<String, Object> createOrder(@RequestBody Map<String, Object> body, HttpSession session) {
        String uid = Auth.uid(session);
        Object quantityValue = body.get("quantity");
        int quantity;
        try {
            quantity = quantityValue == null ? 1 : Integer.parseInt(String.valueOf(quantityValue));
        } catch (Exception ex) {
            throw new ApiException("购买数量格式不正确");
        }
        String productId = str(body.get("product_id"), "商品");
        Map<String, Object> result = orderService.create(uid, productId, quantity,
                str(body.get("receiver_name"), "收货人"), str(body.get("receiver_phone"), "联系电话"), str(body.get("receiver_address"), "收货地址"));
        behaviorService.record(uid, "PLACE_ORDER", productId, String.valueOf(result.get("category_code")));
        return result;
    }

    @GetMapping("/orders")
    public List<Map<String, Object>> orders(HttpSession session) {
        List<Map<String, Object>> orders = jdbc.queryForList("SELECT order_id, total_amount, receiver_name, receiver_phone, receiver_address, status, created_at FROM orders WHERE uid = ? ORDER BY created_at DESC", Auth.uid(session));
        for (Map<String, Object> order : orders) {
            List<Map<String, Object>> items = jdbc.queryForList("SELECT product_id, product_name_snapshot, category_code, unit_price, quantity FROM order_item WHERE order_id = ?", order.get("order_id"));
            order.put("items", items);
        }
        return orders;
    }

    private static String str(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }
}
