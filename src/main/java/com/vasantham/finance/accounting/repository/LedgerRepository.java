package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.entity.Ledger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface LedgerRepository extends JpaRepository<Ledger, Long> {

    boolean existsByCode(String code);

    @Query("SELECT count(l) > 0 FROM Ledger l WHERE lower(l.name) = lower(:name) AND (:exceptId IS NULL OR l.id <> :exceptId)")
    boolean isNameTaken(@Param("name") String name, @Param("exceptId") Long exceptId);

    @Query("SELECT l.code FROM Ledger l WHERE locate(:base, l.code) = 1")
    Set<String> findCodesStartingWith(@Param("base") String base);

    @Query("SELECT l.id FROM Ledger l WHERE l.code = :code AND l.system = true")
    Optional<Long> findSystemLedgerId(@Param("code") String code);

    @Query("SELECT l.id FROM Ledger l JOIN AccountGroup g ON g.id = l.groupId WHERE g.name IN :groups ORDER BY l.id")
    List<Long> findIdsInGroups(@Param("groups") Collection<String> groups);
}
