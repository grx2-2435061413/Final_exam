package com.adecosystem.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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
    private final CartService cartService;
    private final OrderService orderService;
    private final BehaviorService behaviorService;
    private final AddressService addressService;

    public ShopApiController(ProductService productService, CartService cartService, OrderService orderService,
                             BehaviorService behaviorService, AddressService addressService) {
        this.productService = productService;
        this.cartService = cartService;
        this.orderService = orderService;
        this.behaviorService = behaviorService;
        this.addressService = addressService;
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

    @PostMapping("/products/{id}/click")
    public Map<String, Object> clickProduct(@PathVariable("id") String id, HttpSession session) {
        Map<String, Object> product = productService.get(id);
        if (product == null) {
            throw new ApiException(404, "商品不存在");
        }
        behaviorService.record(Auth.uid(session), "CLICK_PRODUCT", id, String.valueOf(product.get("category_code")));
        return Map.of("ok", true);
    }

    @PostMapping("/behavior")
    public Map<String, Object> behavior(@RequestBody Map<String, Object> body, HttpSession session) {
        String eventType = str(body.get("event_type"), "行为类型").toUpperCase();
        String uid = Auth.uid(session);
        if ("CLICK_PRODUCT".equals(eventType)) {
            String productId = str(body.get("product_id"), "商品");
            Map<String, Object> product = productService.get(productId);
            if (product == null) {
                throw new ApiException(404, "商品不存在");
            }
            behaviorService.record(uid, "CLICK_PRODUCT", productId, String.valueOf(product.get("category_code")));
        } else if ("SEARCH".equals(eventType)) {
            String category = body.get("category_code") == null ? null : String.valueOf(body.get("category_code")).trim().toUpperCase();
            if (category != null && !category.isBlank() && !ProductService.CATEGORIES.contains(category)) {
                throw new ApiException("商品类目不存在");
            }
            behaviorService.record(uid, "SEARCH", null, category == null || category.isBlank() ? null : category);
        } else {
            throw new ApiException("不支持的行为类型");
        }
        return Map.of("ok", true);
    }

    @GetMapping("/cart")
    public List<Map<String, Object>> cart(HttpSession session) {
        return cartService.list(Auth.uid(session));
    }

    @PostMapping("/cart")
    public Map<String, Object> addCart(@RequestBody Map<String, Object> body, HttpSession session) {
        String uid = Auth.uid(session);
        Map<String, Object> item = cartService.add(uid, str(body.get("product_id"), "商品"), quantity(body.get("quantity"), 1));
        behaviorService.record(uid, "ADD_CART", String.valueOf(item.get("product_id")), String.valueOf(item.get("category_code")));
        return item;
    }

    @PutMapping("/cart/{id}")
    public Map<String, Object> updateCart(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        return cartService.update(Auth.uid(session), id, quantity(body.get("quantity"), 0));
    }

    @DeleteMapping("/cart/{id}")
    public Map<String, Object> removeCart(@PathVariable("id") String id, HttpSession session) {
        cartService.remove(Auth.uid(session), id);
        return Map.of("ok", true);
    }

    // ------------------------------------------------------------------ receiver addresses
    @GetMapping("/addresses")
    public List<Map<String, Object>> addresses(HttpSession session) {
        return addressService.list(Auth.uid(session));
    }

    @PostMapping("/addresses")
    public Map<String, Object> createAddress(@RequestBody Map<String, Object> body, HttpSession session) {
        return addressService.create(Auth.uid(session), body);
    }

    @PutMapping("/addresses/{id}")
    public Map<String, Object> updateAddress(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        return addressService.update(Auth.uid(session), id, body);
    }

    @PutMapping("/addresses")
    public Map<String, Object> updateAddressByBody(@RequestBody Map<String, Object> body, HttpSession session) {
        return addressService.update(Auth.uid(session), str(body.get("address_id"), "收货信息"), body);
    }

    @DeleteMapping("/addresses/{id}")
    public Map<String, Object> deleteAddress(@PathVariable("id") String id, HttpSession session) {
        addressService.delete(Auth.uid(session), id);
        return Map.of("ok", true);
    }

    @DeleteMapping("/addresses")
    public Map<String, Object> deleteAddressByParam(@RequestParam(value = "address_id", required = false) String id,
                                                    HttpSession session) {
        addressService.delete(Auth.uid(session), id);
        return Map.of("ok", true);
    }

    // ------------------------------------------------------------------ orders
    @PostMapping("/orders")
    public Map<String, Object> createOrder(@RequestBody Map<String, Object> body, HttpSession session) {
        String uid = Auth.uid(session);
        List<OrderService.OrderLine> lines = new ArrayList<>();
        Object itemsValue = body.get("items");
        if (itemsValue instanceof List) {
            for (Object raw : (List<?>) itemsValue) {
                if (!(raw instanceof Map)) {
                    continue;
                }
                Map<?, ?> item = (Map<?, ?>) raw;
                lines.add(new OrderService.OrderLine(str(item.get("product_id"), "商品"), quantity(item.get("quantity"), 1)));
            }
        } else {
            lines.add(new OrderService.OrderLine(str(body.get("product_id"), "商品"), quantity(body.get("quantity"), 1)));
        }

        String receiverName;
        String receiverPhone;
        String receiverAddress;
        Object addressIdValue = body.get("address_id");
        if (addressIdValue != null && !String.valueOf(addressIdValue).isBlank()) {
            // 选择已保存的收货信息时，收货人快照只能由服务端从该用户自己的记录中读取，
            // 浏览器同时提交的 receiver_* 字段会被忽略。
            Map<String, Object> address = addressService.requireOwned(uid, String.valueOf(addressIdValue));
            receiverName = String.valueOf(address.get("receiver_name"));
            receiverPhone = String.valueOf(address.get("receiver_phone"));
            receiverAddress = String.valueOf(address.get("receiver_address"));
        } else {
            receiverName = str(body.get("receiver_name"), "收货人");
            receiverPhone = str(body.get("receiver_phone"), "联系电话");
            receiverAddress = str(body.get("receiver_address"), "收货地址");
        }

        Map<String, Object> order = orderService.create(uid, lines, receiverName, receiverPhone, receiverAddress);
        for (Object raw : (List<?>) order.get("items")) {
            Map<?, ?> item = (Map<?, ?>) raw;
            behaviorService.record(uid, "PLACE_ORDER", String.valueOf(item.get("product_id")), String.valueOf(item.get("category_code")));
        }
        return order;
    }

    @GetMapping("/orders")
    public List<Map<String, Object>> orders(HttpSession session) {
        return orderService.list(Auth.uid(session));
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> order(@PathVariable("id") String id, HttpSession session) {
        return orderService.get(Auth.uid(session), id);
    }

    private static int quantity(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (Exception ex) {
            throw new ApiException("购买数量格式不正确");
        }
    }

    private static String str(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }
}
