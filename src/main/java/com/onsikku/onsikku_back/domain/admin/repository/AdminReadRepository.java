package com.onsikku.onsikku_back.domain.admin.repository;

import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.FamilyItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.MemberItem;
import com.onsikku.onsikku_back.domain.admin.dto.AdminDataResponse.QuestionItem;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class AdminReadRepository {
    private final EntityManager entityManager;

    public long countSoloFamiliesAnsweredBetween(LocalDateTime from, LocalDateTime to) {
        return entityManager.createQuery("""
                select count(distinct f.id)
                from Answer a join a.family f join a.member m
                where a.createdAt between :start and :end
                    and f.withdrawnAt is null and m.withdrawnAt is null and m.family = f
                    and not exists (
                        select 1 from Member other
                        where other.family = f and other.withdrawnAt is null and other.id <> m.id
                    )
                """, Long.class)
                .setParameter("start", from)
                .setParameter("end", to)
                .getSingleResult();
    }

    public Page<MemberItem> findMembers(String query, Pageable pageable) {
        String filter = """
                from Member m left join m.family f
                where :query = '' or locate(:query, lower(m.nickname)) > 0
                    or locate(:query, lower(f.familyName)) > 0
                """;
        String select = """
                select m.id, m.nickname, m.socialType,
                    case when m.withdrawnAt is null then 'ACTIVE' else 'WITHDRAWN' end,
                    f.familyName, m.createdAt
                """;
        return search(select + filter + "order by m.createdAt desc nulls last, m.id desc",
                "select count(m.id) " + filter, MemberItem.class, query, pageable);
    }

    public Page<FamilyItem> findFamilies(String query, Pageable pageable) {
        String filter = "where :query = '' or locate(:query, lower(f.familyName)) > 0";
        String select = """
                select f.id, f.familyName, count(m.id),
                    case when f.withdrawnAt is null then 'ACTIVE' else 'WITHDRAWN' end, f.createdAt
                from Family f left join Member m on m.family = f and m.withdrawnAt is null
                """;
        String groupAndSort = """

                group by f.id, f.familyName, f.withdrawnAt, f.createdAt
                order by f.createdAt desc nulls last, f.id desc
                """;
        Page<FamilyRow> families = search(select + filter + groupAndSort,
                "select count(f.id) from Family f " + filter, FamilyRow.class, query, pageable);
        Map<UUID, FamilyAnswerStats> statsByFamily = findFamilyAnswerStats(families);

        return families.map(family -> {
            FamilyAnswerStats stats = statsByFamily.get(family.id());
            return new FamilyItem(family.id(), family.name(), family.memberCount(), family.status(), family.createdAt(),
                    stats == null ? 0L : stats.answerCount(), stats == null ? null : stats.lastAnsweredAt());
        });
    }

    private Map<UUID, FamilyAnswerStats> findFamilyAnswerStats(Page<FamilyRow> families) {
        if (families.isEmpty()) {
            return Map.of();
        }

        List<UUID> familyIds = families.stream().map(FamilyRow::id).toList();
        return entityManager.createQuery("""
                select a.family.id, count(a.id), max(a.createdAt)
                from Answer a
                where a.family.id in :familyIds
                group by a.family.id
                """, FamilyAnswerStats.class)
                .setParameter("familyIds", familyIds)
                .getResultList().stream()
                .collect(Collectors.toMap(FamilyAnswerStats::familyId, Function.identity()));
    }

    public Page<QuestionItem> findQuestions(String query, Pageable pageable) {
        String filter = """
                from Question q
                where :query = '' or locate(:query, lower(q.id)) > 0
                    or locate(:query, lower(q.content)) > 0 or locate(:query, lower(q.category)) > 0
                """;
        return search("select q.id, q.content, q.category, q.isActive, q.createdAt " + filter
                        + "order by q.createdAt desc nulls last, q.id desc",
                "select count(q.id) " + filter, QuestionItem.class, query, pageable);
    }

    private <T> Page<T> search(String select, String count, Class<T> rowType, String query, Pageable pageable) {
        String term = query.strip().toLowerCase(Locale.ROOT);
        List<T> rows = entityManager.createQuery(select, rowType)
                .setParameter("query", term)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        return PageableExecutionUtils.getPage(rows, pageable, () -> entityManager.createQuery(count, Long.class)
                .setParameter("query", term)
                .getSingleResult());
    }

    private record FamilyRow(UUID id, String name, Long memberCount, String status, LocalDateTime createdAt) {
    }

    private record FamilyAnswerStats(UUID familyId, Long answerCount, LocalDateTime lastAnsweredAt) {
    }
}
