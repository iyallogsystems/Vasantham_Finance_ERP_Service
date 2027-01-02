package com.vasantham.finance.loan.service;

import com.vasantham.finance.customer.entity.Customer;
import com.vasantham.finance.customer.service.CustomerService;
import com.vasantham.finance.loan.dto.CustomerStatement;
import com.vasantham.finance.loan.dto.Dashboard;
import com.vasantham.finance.loan.dto.InterestBalance;
import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.LoanRow;
import com.vasantham.finance.loan.dto.PrincipalBalance;
import com.vasantham.finance.loan.dto.StatusTotal;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.entity.LoanReceipt;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.enums.LoanStatus;
import com.vasantham.finance.loan.repository.LoanReceiptRepository;
import com.vasantham.finance.loan.repository.LoanRepository;
import com.vasantham.finance.loan.strategy.LoanRuleProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Dashboard and loan reports. */
@Service
@Transactional(readOnly = true)
public class LoanReportService {

    private final LoanRepository loans;
    private final LoanReceiptRepository receipts;
    private final LoanBalanceService balances;
    private final CustomerService customers;
    private final LoanRuleProperties rules;
    private final Clock clock;

    public LoanReportService(LoanRepository loans, LoanReceiptRepository receipts, LoanBalanceService balances,
                             CustomerService customers, LoanRuleProperties rules, Clock clock) {
        this.loans = loans;
        this.receipts = receipts;
        this.balances = balances;
        this.customers = customers;
        this.rules = rules;
        this.clock = clock;
    }

    public Dashboard dashboard(CollectionType type) {
        Map<LoanStatus, Dashboard.Total> totals = loans.totalsByStatus(type).stream()
                .collect(Collectors.toMap(StatusTotal::status, t -> new Dashboard.Total(t.count(), t.principal())));
        Dashboard.Total none = new Dashboard.Total(0, BigDecimal.ZERO);
        Collection<LoanPosition> active = positionsToday(loans.findActive(type)).values();
        return new Dashboard(
                totals.getOrDefault(LoanStatus.ACTIVE, none),
                totals.getOrDefault(LoanStatus.CLOSED, none),
                totals.getOrDefault(LoanStatus.SETTLED, none),
                total(active, LoanPosition::interest),
                total(active, LoanPosition::defaultAmount),
                total(active, LoanPosition::principal));
    }

    public List<PrincipalBalance> principalBalance(CollectionType type) {
        List<LoanRow> rows = loans.findActive(type);
        Map<Long, LoanPosition> positions = positionsToday(rows);
        return rows.stream().map(row -> {
            Loan loan = row.loan();
            BigDecimal remaining = positions.get(loan.getId()).principal();
            return new PrincipalBalance(loan.getId(), loan.getLoanNo(), loan.getCustomerId(), row.customerName(),
                    loan.getPrincipalAmount(), remaining, loan.getPrincipalAmount().subtract(remaining));
        }).toList();
    }

    public List<InterestBalance> balanceSheet(CollectionType type) {
        List<LoanRow> rows = loans.findActive(type);
        Map<Long, LoanPosition> positions = positionsToday(rows);
        return rows.stream().map(row -> {
            LoanPosition p = positions.get(row.loan().getId());
            return new InterestBalance(row.loan().getId(), row.loan().getLoanNo(), row.loan().getCustomerId(),
                    row.customerName(), p.principal(), p.interest().add(p.defaultAmount()));
        }).toList();
    }

    /** One customer's loans, and the payments of this financial year with the balance after each. */
    public CustomerStatement statement(Long customerId) {
        Customer customer = customers.find(customerId);
        LocalDate today = LocalDate.now(clock);
        LocalDate from = financialYearStart(today);

        List<Loan> customerLoans = loans.findOfCustomer(customerId).stream().map(LoanRow::loan).toList();
        Map<Long, Loan> byId = customerLoans.stream().collect(Collectors.toMap(Loan::getId, Function.identity()));
        Map<Long, BigDecimal> balance = customerLoans.stream()
                .collect(Collectors.toMap(Loan::getId, Loan::getPrincipalAmount));

        List<CustomerStatement.Entry> entries = new ArrayList<>();
        List<LoanReceipt> payments = byId.isEmpty() ? List.of() : receipts.findLive(byId.keySet());
        for (LoanReceipt r : payments) {
            BigDecimal after = balance.merge(r.getLoanId(), r.getPrincipalPaid(), BigDecimal::subtract);
            if (!r.getReceiptDate().isBefore(from)) {
                entries.add(new CustomerStatement.Entry(r.getReceiptDate(), r.getLoanId(),
                        byId.get(r.getLoanId()).getLoanNo(), r.getVoucherId(), r.getPrincipalPaid(),
                        r.getInterestPaid(), r.getDefaultPaid(), r.getInterestRefund(), after));
            }
        }
        // A closed or settled loan owes nothing: any principal left was waived.
        List<CustomerStatement.LoanLine> lines = customerLoans.stream()
                .map(l -> new CustomerStatement.LoanLine(l.getId(), l.getLoanNo(), l.getPrincipalAmount(),
                        l.getMonthlyRate(), l.getLoanDate(), l.getStatus(),
                        l.isActive() ? balance.get(l.getId()) : BigDecimal.ZERO))
                .toList();
        return new CustomerStatement(customerId, customer.getName(), customer.getPhone(), from, today, lines,
                entries);
    }

    private Map<Long, LoanPosition> positionsToday(List<LoanRow> rows) {
        return balances.positions(rows.stream().map(LoanRow::loan).toList(), LocalDate.now(clock));
    }

    private LocalDate financialYearStart(LocalDate today) {
        LocalDate start = LocalDate.of(today.getYear(), rules.financialYearStartMonth(), 1);
        return start.isAfter(today) ? start.minusYears(1) : start;
    }

    private static BigDecimal total(Collection<LoanPosition> positions, Function<LoanPosition, BigDecimal> part) {
        return positions.stream().map(part).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
