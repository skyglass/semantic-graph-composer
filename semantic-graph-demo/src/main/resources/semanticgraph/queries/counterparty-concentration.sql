-- Counterparty concentration (report-the-banks-money-flows/2): the share of each customer's outgoing money that goes to
-- their largest counterparty, as a percentage with one decimal; a share above 80 % is a mule signal. The customer of an
-- account is its beneficial owner, and an account without one is listed as :noOwner.
WITH sent AS (
    SELECT COALESCE(sc.full_name, :noOwner) AS sender,
           COALESCE(rc.full_name, :noOwner) AS receiver,
           SUM(t.amount) AS amount
    FROM transfer t
    JOIN account sa ON sa.account_number = t.source_id
    LEFT JOIN customer sc ON sc.customer_id = sa.beneficial_owner_id
    JOIN account ra ON ra.account_number = t.target_id
    LEFT JOIN customer rc ON rc.customer_id = ra.beneficial_owner_id
    WHERE t.deleted_at IS NULL
    GROUP BY 1, 2
),
shares AS (
    SELECT sender, receiver,
           ROUND(100 * amount / SUM(amount) OVER (PARTITION BY sender), 1) AS share_percent,
           ROW_NUMBER() OVER (PARTITION BY sender ORDER BY amount DESC, receiver) AS place
    FROM sent
)
SELECT sender, receiver AS largest_counterparty, share_percent, share_percent > 80 AS mule_signal
FROM shares
WHERE place = 1
ORDER BY share_percent DESC, sender
