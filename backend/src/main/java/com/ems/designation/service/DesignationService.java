package com.ems.designation.service;

import com.ems.common.exception.BusinessRuleException;
import com.ems.designation.dto.DesignationResponse;
import com.ems.designation.entity.Designation;
import com.ems.designation.repository.DesignationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class DesignationService {

    private final DesignationRepository designationRepository;

    public DesignationService(DesignationRepository designationRepository) {
        this.designationRepository = designationRepository;
    }

    public List<DesignationResponse> listActive() {
        return designationRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(d -> new DesignationResponse(d.getId(), d.getName(), d.isActive()))
                .toList();
    }

    /** Validates that the designation is a managed, active value and returns the canonical name. */
    public String requireValidDesignation(String designation) {
        String value = designation == null ? "" : designation.trim();
        if (value.isEmpty()) {
            throw new BusinessRuleException("Designation is required");
        }
        Designation found = designationRepository.findByNameIgnoreCase(value)
                .orElseThrow(() -> new BusinessRuleException("Invalid designation. Select a value from the managed designation list."));
        if (!found.isActive()) {
            throw new BusinessRuleException("Designation is no longer active. Select a current designation.");
        }
        return found.getName(); // canonical casing
    }
}
