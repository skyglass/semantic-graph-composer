-- Personal and business accounts compared (report-the-banks-money-flows/3): per month in :zone (UTC) and kind of the
-- sending account, the number of transfers, their total, their average, and their median, with two decimals. A business
-- account is an account whose kind is business (BusinessAccount has no table of its own).
SELECT CAST(EXTRACT(YEAR FROM timezone(:zone, t.booked_at)) AS INTEGER) AS booked_year,
       CAST(EXTRACT(MONTH FROM timezone(:zone, t.booked_at)) AS INTEGER) AS booked_month,
       a.kind,
       COUNT(*) AS transfers,
       SUM(t.amount) AS total,
       ROUND(AVG(t.amount), 2) AS average,
       ROUND(CAST(percentile_cont(0.5) WITHIN GROUP (ORDER BY t.amount) AS NUMERIC), 2) AS median
FROM transfer t
JOIN account a ON a.account_number = t.source_id
WHERE t.deleted_at IS NULL
GROUP BY 1, 2, 3
ORDER BY 1, 2, 3
