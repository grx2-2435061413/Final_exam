package com.adecosystem.shop;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;

@RestController
@RequestMapping("/api/admin")
public class ShopAdminApiController {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final ProductService productService;

    public ShopAdminApiController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, ProductService productService) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.productService = productService;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body, HttpSession session) {
        String name = str(body.get("username"), "用户名");
        String password = str(body.get("password"), "密码");
        Map<String, Object> admin;
        try {
            admin = jdbc.queryForMap("SELECT admin_id, display_name, password_hash, status FROM site_admin WHERE login_name = ?", name);
        } catch (EmptyResultDataAccessException ex) {
            throw new ApiException(401, "用户名或密码错误");
        }
        if (!"ACTIVE".equals(String.valueOf(admin.get("status"))) || !passwordEncoder.matches(password, String.valueOf(admin.get("password_hash")))) {
            throw new ApiException(401, "用户名或密码错误");
        }
        session.setAttribute("adminId", admin.get("admin_id"));
        session.setAttribute("adminRole", "SITE_ADMIN");
        session.setAttribute("adminName", admin.get("display_name"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adminId", admin.get("admin_id"));
        data.put("name", admin.get("display_name"));
        data.put("role", "SITE_ADMIN");
        return data;
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adminId", Auth.adminId(session));
        data.put("name", session.getAttribute("adminName"));
        data.put("role", Auth.adminRole(session));
        return data;
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpSession session) {
        session.invalidate();
        return Map.of("ok", true);
    }

    @GetMapping("/products")
    public List<Map<String, Object>> products(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        return productService.listAll();
    }

    @PostMapping("/products")
    public Map<String, Object> createProduct(@RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        return productService.create(body);
    }

    @PutMapping("/products/{id}")
    public Map<String, Object> updateProduct(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        return productService.update(id, body);
    }

    @GetMapping("/orders")
    public List<Map<String, Object>> orders(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        List<Map<String, Object>> orders = jdbc.queryForList("SELECT order_id, uid, total_amount, receiver_name, receiver_phone, receiver_address, status, created_at FROM orders ORDER BY created_at DESC LIMIT 200");
        for (Map<String, Object> order : orders) {
            order.put("items", jdbc.queryForList("SELECT product_id, product_name_snapshot, category_code, unit_price, quantity FROM order_item WHERE order_id = ?", order.get("order_id")));
        }
        return orders;
    }

    @GetMapping("/behavior-events")
    public List<Map<String, Object>> behaviorEvents(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        return jdbc.queryForList("SELECT event_id, uid, event_type, product_id, category_code, occurred_at, report_status, retry_count FROM behavior_event ORDER BY occurred_at DESC LIMIT 100");
    }

    private static String str(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }
}
