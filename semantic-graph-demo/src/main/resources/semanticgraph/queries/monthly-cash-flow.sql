-- Monthly cash flow per customer: inflow, outflow, net, running balance, and rank in the month
-- (report-the-banks-money-flows/1). A transfer counts in its month in :zone (UTC), whatever the session's time zone; the
-- customer of an account is its beneficial owner, and an account without one is listed as :noOwner. Customers with the
-- same net amount in a month share a rank and are ordered by name.
WITH movement AS (
    SELECT t.target_id AS account_number, t.amount AS inflow, 0 AS outflow, timezone(:zone, t.booked_at) AS booked_local
    FROM transfer t
    WHERE t.deleted_at IS NULL
    UNION ALL
    SELECT t.source_id AS account_number, 0 AS inflow, t.amount AS outflow, timezone(:zone, t.booked_at) AS booked_local
    FROM transfer t
    WHERE t.deleted_at IS NULL
),
monthly AS (
    SELECT COALESCE(c.full_name, :noOwner) AS customer,
           CAST(EXTRACT(YEAR FROM m.booked_local) AS INTEGER) AS booked_year,
           CAST(EXTRACT(MONTH FROM m.booked_local) AS INTEGER) AS booked_month,
           SUM(m.inflow) AS inflow,
           SUM(m.outflow) AS outflow,
           SUM(m.inflow) - SUM(m.outflow) AS net
    FROM movement m
    JOIN account a ON a.account_number = m.account_number
    LEFT JOIN customer c ON c.customer_id = a.beneficial_owner_id
    GROUP BY 1, 2, 3
)
SELECT customer, booked_year, booked_month, inflow, outflow, net,
       SUM(net) OVER (PARTITION BY customer ORDER BY booked_year, booked_month) AS running_balance,
       RANK() OVER (PARTITION BY booked_year, booked_month ORDER BY net DESC) AS month_rank
FROM monthly
ORDER BY booked_year, booked_month, month_rank, customer
