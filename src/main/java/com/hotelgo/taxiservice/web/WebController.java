package com.hotelgo.taxiservice.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class WebController {

    @GetMapping("/")
    public String index() {
        return "dashboard";
    }

    @GetMapping("/perfil")
    public String perfil() {
        return "perfil";
    }

    @GetMapping("/viajes")
    public String viajes() {
        return "viajes";
    }

    @GetMapping("/configuracion")
    public String configuracion() {
        return "configuracion";
    }

    @GetMapping("/conductores")
    public String conductores() {
        return "conductores";
    }

    @GetMapping("/hoteles")
    public String hoteles() {
        return "hoteles";
    }
}
