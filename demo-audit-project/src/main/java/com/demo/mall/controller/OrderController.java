package com.demo.mall.controller;

import com.demo.mall.common.GetMapping;
import com.demo.mall.common.PostMapping;
import com.demo.mall.common.RestController;
import com.demo.mall.mapper.OrderMapper;
import com.demo.mall.model.Order;
import com.demo.mall.service.OrderService;

import java.util.List;

/**
 * 订单接口控制器：
 * 用于测试 SafeCode 跨文件调用链上下文提取（Controller -> Service -> Mapper XML）
 * 以及水平越权 (IDOR)、垂直越权 (鉴权缺失)、并发竞态、金额篡改等语义漏洞识别。
 */
@RestController("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final OrderMapper orderMapper;

    public OrderController(OrderService orderService, OrderMapper orderMapper) {
        this.orderService = orderService;
        this.orderMapper = orderMapper;
    }

    // 1. 跨文件 SQL 注入：Controller -> OrderService.searchOrders -> OrderMapper.xml (${keyword} / ${sortField})
    @GetMapping("/search")
    public List<Order> search(String keyword, String sortField) {
            java.util.List<String> allowedFields = java.util.Arrays.asList("id", "create_time", "total_amount");
            if (sortField != null && !allowedFields.contains(sortField)) {
                throw new IllegalArgumentException("Invalid sort field");
            }
            return orderService.searchOrders(keyword, sortField);
    }

    // 2. 水平越权 IDOR (CWE-639)：未校验查询出的 order.getUserId() 是否等于 currentLoginUserId
    @GetMapping("/detail")
    public Order getOrderDetail(Long orderId, Long currentLoginUserId) {
            Order order = orderMapper.findById(orderId);
            if (order != null && !order.getUserId().equals(currentLoginUserId)) {
                throw new SecurityException("Access denied");
            }
            return order;
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
        public String forceDeleteOrder(Long orderId) {
            orderMapper.deleteById(orderId);
            public String redeem(Long userId, String couponCode) {
                    // 修复建议：在 Service 层使用数据库原子更新，或在 Controller 层引入分布式锁防止并发
                    boolean ok = orderService.redeemCoupon(userId, couponCode);
                    return ok ? "success" : "out_of_stock";
        orderMapper.deleteById(orderId);
        return "deleted";
    }
public java.math.BigDecimal checkout(Long productId, int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Invalid quantity");
        }
        return orderService.calculatePayAmountSecure(productId, count);
    @PostMapping("/coupons/redeem")
    public String redeem(Long userId, String couponCode) {
        boolean ok = orderService.redeemCoupon(userId, couponCode);
        return ok ? "success" : "out_of_stock";
    }

    // 5. 支付金额与数量篡改 (CWE-190)
    @PostMapping("/checkout")
    public double checkout(double clientPrice, int count) {
        return orderService.calculatePayAmount(clientPrice, count);
    }
}
