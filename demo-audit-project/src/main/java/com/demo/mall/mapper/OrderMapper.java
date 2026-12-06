package com.demo.mall.mapper;

import com.demo.mall.common.Mapper;
import com.demo.mall.model.Order;

import java.util.List;

@Mapper
public interface OrderMapper {

    List<Order> findOrdersSorted(String keyword, String sortField);

    Order findById(Long orderId);

    void deleteById(Long orderId);

    int getCouponStock(String couponCode);

    void decreaseCouponStock(String couponCode);
}
