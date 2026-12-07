package com.onsikku.onsikku_back.domain.admin.dto;

import com.onsikku.onsikku_back.domain.answer.domain.ReportReason;
import com.onsikku.onsikku_back.domain.answer.domain.ReportTargetType;
import com.onsikku.onsikku_back.domain.member.domain.SocialType;
import org.springframework.data.domain.Page;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class AdminDataResponse {
    private AdminDataResponse() {
    }

    public record Overview(long members, long families, long questions, long reports,
                           long soloFamiliesAnsweredLast7Days) {
    }

    public record Results<T>(List<T> items, int page, int totalPages, long totalElements) {
        public static <T> Results<T> from(Page<T> results) {
            return new Results<>(results.getContent(), results.getNumber(),
                    results.getTotalPages(), results.getTotalElements());
        }
    }

    public record MemberItem(UUID id, String name, SocialType socialType, String status,
                             String familyName, LocalDateTime createdAt) {
    }

    public record FamilyItem(UUID id, String name, Long memberCount, String status, LocalDateTime createdAt,
                             Long answerCount, LocalDateTime lastAnsweredAt) {
    }

    public record QuestionItem(String id, String content, String category, Boolean active, LocalDateTime createdAt) {
    }

    public record ReportItem(UUID id, ReportTargetType targetType, UUID targetId,
                             ReportReason reason, LocalDateTime createdAt) {
    }

    public record ReportDetail(UUID id, ReportTargetType targetType, UUID targetId, ReportReason reason,
                               LocalDateTime createdAt, UUID reporterId, String targetName,
                               String targetPreview, boolean targetAvailable) {
    }
}
