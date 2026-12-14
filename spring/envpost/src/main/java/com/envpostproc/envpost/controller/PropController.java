package com.envpostproc.envpost.controller;

import com.envpostproc.envpost.config.PropTest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/app")
public class PropController {

    private final PropTest propTest;

    public PropController(PropTest propTest) {
        this.propTest = propTest;
    }

    @GetMapping("/msg")

    public String getMsg(){

        return propTest.getMessage();
    }

}
