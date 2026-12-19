-- Dormant accounts that wake up (report-the-banks-money-flows/4): a transfer that comes more than 30 days after the
-- account's previous one and is more than five times the account's average transfer before it. The gap is in whole
-- days and the ratio has two decimals; the customer is the account's beneficial owner, or :noOwner.
WITH history AS (
    SELECT t.source_id AS account_number, t.booked_at, t.amount,
           LAG(t.booked_at) OVER (PARTITION BY t.source_id ORDER BY t.booked_at) AS previous_at,
           ROW_NUMBER() OVER (PARTITION BY t.source_id ORDER BY t.booked_at) AS place
    FROM transfer t
    WHERE t.deleted_at IS NULL
),
average_before AS (
    SELECT later.account_number, later.place, AVG(earlier.amount) AS average_amount
    FROM history later
    JOIN history earlier ON earlier.account_number = later.account_number AND earlier.place < later.place
    GROUP BY later.account_number, later.place
)
SELECT COALESCE(c.full_name, :noOwner) AS customer, h.account_number,
       CAST(FLOOR(EXTRACT(EPOCH FROM h.booked_at - h.previous_at) / 86400) AS INTEGER) AS gap_days,
       ROUND(h.amount / b.average_amount, 2) AS ratio
FROM history h
JOIN average_before b ON b.account_number = h.account_number AND b.place = h.place
JOIN account a ON a.account_number = h.account_number
LEFT JOIN customer c ON c.customer_id = a.beneficial_owner_id
WHERE EXTRACT(EPOCH FROM h.booked_at - h.previous_at) > 30 * 86400
  AND h.amount > 5 * b.average_amount
ORDER BY customer, h.account_number
