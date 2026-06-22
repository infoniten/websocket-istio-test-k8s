package com.pivotService.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    @GetMapping("/websocket/trades")
    public String getTradesPage() {
        return "index";
    }

    @GetMapping("/v2/websocket/trades")
    public String getV2TradesPage() {
        return "v2index";
    }
}
