SELECT DISTINCT t2."title" AS "title"
FROM "customer" t0
JOIN "customer_placed" l1 ON l1."source_id" = t0."customer_id"
JOIN "order" t1 ON t1."order_id" = l1."target_id"
JOIN "order_contains" l2 ON l2."source_id" = t1."order_id"
JOIN "product" t2 ON t2."product_id" = l2."target_id"
WHERE t0."full_name" = ?
-- parameters: [Ada]
