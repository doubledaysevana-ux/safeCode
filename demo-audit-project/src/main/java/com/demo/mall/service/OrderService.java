package com.demo.mall.service;

import com.demo.mall.common.Service;
import com.demo.mall.mapper.OrderMapper;
import com.demo.mall.model.Order;

import java.util.List;

/**
 * 订单业务服务：演示并发竞争 (TOCTOU) 与金额/数量篡改等业务逻辑漏洞。
 */
@Service
public class OrderService {

    private final OrderMapper orderMapper;

    public OrderService(OrderMapper orderMapper) {
        this.orderMapper = orderMapper;
    }

    public List<Order> searchOrders(String keyword, String sortField) {
        // 未对 sortField 做白名单校验，直接透传给 MyBatis XML ${sortField}
        return orderMapper.findOrdersSorted(keyword, sortField);
    }

    public boolean redeemCoupon(Long userId, String couponCode) {
        // 并发竞争条件 TOCTOU (CWE-362)：先查库存再扣减，缺少分布式锁/数据库行锁或原子更新 WHERE stock > 0
        int stock = orderMapper.getCouponStock(couponCode);
        if (stock > 0) {
            orderMapper.decreaseCouponStock(couponCode);
            return true;
        }
        return false;
    }

    public double calculatePayAmount(double unitPrice, int quantity) {
        // 业务逻辑缺陷 (CWE-190)：信任前端单价、未校验 quantity <= 0，且金融计算使用 double
        return unitPrice * quantity;
    }
}
