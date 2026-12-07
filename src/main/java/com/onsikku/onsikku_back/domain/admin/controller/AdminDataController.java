package com.onsikku.onsikku_back.domain.admin.controller;

import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.FamilyItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.MemberItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.Overview;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.QuestionItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.ReportDetail;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.ReportItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.Results;
import com.onsikku.onsikku_back.domain.admin.service.AdminDataService;
import com.onsikku.onsikku_back.domain.answer.domain.ReportTargetType;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.UUID;

import static com.onsikku.onsikku_back.domain.admin.service.AdminDataService.MAX_PAGE;

@Hidden
@RestController
@RequestMapping("/admin/api")
@RequiredArgsConstructor
public class AdminDataController {
    private final AdminDataService adminDataService;

    @GetMapping("/overview")
    public Overview overview() {
        return adminDataService.overview();
    }

    @GetMapping("/members")
    public Results<MemberItem> members(@RequestParam(defaultValue = "") @Size(max = 100) String query,
                                       @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return adminDataService.members(query, page);
    }

    @GetMapping("/families")
    public Results<FamilyItem> families(@RequestParam(defaultValue = "") @Size(max = 100) String query,
                                        @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return adminDataService.families(query, page);
    }

    @GetMapping("/questions")
    public Results<QuestionItem> questions(@RequestParam(defaultValue = "") @Size(max = 100) String query,
                                            @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return adminDataService.questions(query, page);
    }

    @GetMapping("/reports")
    public Results<ReportItem> reports(@RequestParam(required = false) ReportTargetType targetType,
                                       @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page) {
        return adminDataService.reports(targetType, page);
    }

    @GetMapping("/reports/{id}")
    public ResponseEntity<ReportDetail> report(@PathVariable UUID id) {
        return ResponseEntity.of(adminDataService.report(id));
    }

    @ExceptionHandler({HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void invalidRequest() {
    }
}
