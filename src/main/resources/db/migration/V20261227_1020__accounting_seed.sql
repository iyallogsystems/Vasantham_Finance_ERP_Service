-- Accounting module: data every environment needs.
INSERT INTO branch (code, name) VALUES ('MAIN', 'Main branch');

INSERT INTO financial_year (code, start_date, end_date) VALUES ('2026-27', '2026-04-01', '2027-03-31');

INSERT INTO account_group (name, side, normal_balance, is_cash_bank) VALUES
    ('Capital Account',          'LIABILITY', 'CR', false),
    ('Loans (Liability)',        'LIABILITY', 'CR', false),
    ('Current Liabilities',      'LIABILITY', 'CR', false),
    ('Fixed Assets',             'ASSET',     'DR', false),
    ('Loans & Advances (Asset)', 'ASSET',     'DR', false),
    ('Bank Accounts',            'ASSET',     'DR', true),
    ('Cash-in-hand',             'ASSET',     'DR', true),
    ('Direct Incomes',           'INCOME',    'CR', false),
    ('Indirect Incomes',         'INCOME',    'CR', false),
    ('Direct Expenses',          'EXPENSE',   'DR', false),
    ('Indirect Expenses',        'EXPENSE',   'DR', false);

-- System ledgers the loan screens post to. Bank accounts are added from the app.
INSERT INTO ledger (group_id, branch_id, code, name, is_system)
SELECT g.id, b.id, x.code, x.name, true
  FROM (VALUES
        ('Cash-in-hand',      'CASH',       'Cash'),
        ('Capital Account',   'CAPITAL',    'Owner''s capital'),
        ('Capital Account',   'DRAWINGS',   'Owner''s drawings'),
        ('Direct Incomes',    'INTEREST',   'Interest income'),
        ('Direct Incomes',    'DEFAULT',    'Default income'),
        ('Direct Incomes',    'DOCCHARGE',  'Document charges'),
        ('Direct Expenses',   'COMMISSION', 'Broker commission'),
        ('Indirect Expenses', 'WAIVER',     'Loan amount waived')
       ) AS x (group_name, code, name)
  JOIN account_group g ON g.name = x.group_name
  LEFT JOIN branch b   ON b.code = 'MAIN' AND x.code = 'CASH';
