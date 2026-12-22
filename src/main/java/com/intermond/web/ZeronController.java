package com.intermond.web;

import com.intermond.port.ZeronGateway;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class ZeronController {

    private final ZeronGateway zeron;

    public ZeronController(ZeronGateway zeron) {
        this.zeron = zeron;
    }

    @GetMapping("/zeron")
    public String menu(Model model) {
        model.addAttribute("menu", zeron.menu());
        return "zeron";
    }

    @GetMapping("/zeron/node")
    public String report(@RequestParam String path, Model model) {
        model.addAttribute("path", path);
        model.addAttribute("table", zeron.report(path));
        return "zeron_node";
    }
}
