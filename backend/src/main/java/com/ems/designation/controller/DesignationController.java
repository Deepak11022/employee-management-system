package com.ems.designation.controller;

import com.ems.designation.dto.DesignationResponse;
import com.ems.designation.service.DesignationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/designations")
@Tag(name = "Designations", description = "Managed designation options")
public class DesignationController {

    private final DesignationService designationService;

    public DesignationController(DesignationService designationService) {
        this.designationService = designationService;
    }

    @GetMapping
    public ResponseEntity<List<DesignationResponse>> list() {
        return ResponseEntity.ok(designationService.listActive());
    }
}
