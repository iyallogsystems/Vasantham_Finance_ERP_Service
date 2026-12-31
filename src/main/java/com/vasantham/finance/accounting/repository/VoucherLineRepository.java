package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.entity.VoucherLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VoucherLineRepository extends JpaRepository<VoucherLine, Long> {

    List<VoucherLine> findByVoucherIdOrderByLineNo(Long voucherId);
}
