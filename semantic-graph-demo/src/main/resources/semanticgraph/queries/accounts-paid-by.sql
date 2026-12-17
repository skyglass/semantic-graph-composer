-- The accounts that received money directly from the accounts a customer owns (follow-the-money).
SELECT p.target_id AS account_number
FROM customer_owns o
JOIN account_paid_to p ON p.source_id = o.target_id
WHERE o.source_id = :customer
ORDER BY account_number
