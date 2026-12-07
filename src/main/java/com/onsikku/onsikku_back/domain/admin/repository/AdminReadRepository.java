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

import java.util.List;
import java.util.Locale;

@Repository
@RequiredArgsConstructor
public class AdminReadRepository {
    private final EntityManager entityManager;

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
        return search(select + filter + groupAndSort,
                "select count(f.id) from Family f " + filter, FamilyItem.class, query, pageable);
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
}
