package com.demo.mall;

import com.demo.mall.controller.OrderController;
import com.demo.mall.controller.UserAdminController;

public class MallDemoApplication {

    public static void main(String[] args) {
        System.out.println("SafeCode Audit Demo Project (demo-mall) initialized.");
        System.out.println("Controllers ready: " + OrderController.class.getSimpleName()
                + ", " + UserAdminController.class.getSimpleName());
    }
}
