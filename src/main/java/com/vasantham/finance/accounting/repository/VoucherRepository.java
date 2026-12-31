package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.entity.Voucher;
import com.vasantham.finance.accounting.enums.VoucherStatus;
import com.vasantham.finance.accounting.enums.VoucherType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VoucherRepository extends JpaRepository<Voucher, Long> {

    Optional<Voucher> findByRequestId(String requestId);

    List<Voucher> findByFyIdAndTypeAndStatus(Long fyId, VoucherType type, VoucherStatus status);
}
