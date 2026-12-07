package com.onsikku.onsikku_back.domain.admin.service;

import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.FamilyItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.MemberItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.Overview;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.QuestionItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.ReportDetail;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.ReportItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.Results;
import com.onsikku.onsikku_back.domain.admin.repository.AdminReadRepository;
import com.onsikku.onsikku_back.domain.answer.domain.Report;
import com.onsikku.onsikku_back.domain.answer.domain.ReportTargetType;
import com.onsikku.onsikku_back.domain.answer.repository.AnswerRepository;
import com.onsikku.onsikku_back.domain.answer.repository.CommentRepository;
import com.onsikku.onsikku_back.domain.answer.repository.ReportRepository;
import com.onsikku.onsikku_back.domain.member.repository.FamilyRepository;
import com.onsikku.onsikku_back.domain.member.repository.MemberRepository;
import com.onsikku.onsikku_back.domain.question.repository.QuestionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminDataService {
    public static final int PAGE_SIZE = 20;
    public static final int MAX_PAGE = Integer.MAX_VALUE / PAGE_SIZE;
    private static final int PREVIEW_LENGTH = 240;
    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");

    private final AdminReadRepository adminReadRepository;
    private final MemberRepository memberRepository;
    private final FamilyRepository familyRepository;
    private final QuestionRepository questionRepository;
    private final ReportRepository reportRepository;
    private final AnswerRepository answerRepository;
    private final CommentRepository commentRepository;

    public Overview overview() {
        LocalDateTime now = LocalDateTime.now(SEOUL_ZONE);
        return new Overview(memberRepository.count(), familyRepository.count(),
                questionRepository.count(), reportRepository.count(),
                adminReadRepository.countSoloFamiliesAnsweredBetween(now.minusDays(7), now));
    }

    public Results<MemberItem> members(String query, int page) {
        return Results.from(adminReadRepository.findMembers(query, PageRequest.of(page, PAGE_SIZE)));
    }

    public Results<FamilyItem> families(String query, int page) {
        return Results.from(adminReadRepository.findFamilies(query, PageRequest.of(page, PAGE_SIZE)));
    }

    public Results<QuestionItem> questions(String query, int page) {
        return Results.from(adminReadRepository.findQuestions(query, PageRequest.of(page, PAGE_SIZE)));
    }

    public Results<ReportItem> reports(ReportTargetType targetType, int page) {
        Pageable pageable = PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Report> reports = targetType == null
                ? reportRepository.findAll(pageable)
                : reportRepository.findByTargetType(targetType, pageable);
        return Results.from(reports.map(report -> new ReportItem(report.getId(), report.getTargetType(),
                report.getTargetId(), report.getReason(), report.getCreatedAt())));
    }

    public Optional<ReportDetail> report(UUID id) {
        return reportRepository.findById(id).map(report -> {
            Optional<ReportTarget> target = findTarget(report);
            return new ReportDetail(report.getId(), report.getTargetType(), report.getTargetId(),
                    report.getReason(), report.getCreatedAt(), report.getReporterId(),
                    target.map(ReportTarget::name).orElse(null), target.map(ReportTarget::preview).orElse(null),
                    target.isPresent());
        });
    }

    private Optional<ReportTarget> findTarget(Report report) {
        UUID targetId = report.getTargetId();
        return switch (report.getTargetType()) {
            case MEMBER -> memberRepository.findById(targetId)
                    .filter(member -> !member.isWithdrawn())
                    .map(member -> new ReportTarget(member.getNickname(), null));
            case ANSWER -> answerRepository.findById(targetId)
                    .map(answer -> new ReportTarget(answer.getMember().getNickname(), preview(answer.extractTextContent())));
            case COMMENT -> commentRepository.findByIdWithMember(targetId)
                    .filter(comment -> comment.getDeletedAt() == null)
                    .map(comment -> new ReportTarget(comment.getMember().getNickname(), preview(comment.getContent())));
        };
    }

    private String preview(String content) {
        String text = content.strip();
        if (text.isEmpty()) {
            return null;
        }
        if (text.codePointCount(0, text.length()) <= PREVIEW_LENGTH) {
            return text;
        }
        int end = text.offsetByCodePoints(0, PREVIEW_LENGTH - 1);
        return text.substring(0, end).stripTrailing() + "…";
    }

    private record ReportTarget(String name, String preview) {
    }
}
