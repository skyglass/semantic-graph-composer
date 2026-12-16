CREATE TABLE IF NOT EXISTS "shop"."customer" (
    "customer_id" TEXT PRIMARY KEY,
    "full_name" TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS "shop"."customer_placed" (
    "source_id" TEXT NOT NULL,
    "target_id" TEXT NOT NULL,
    PRIMARY KEY ("source_id", "target_id")
);
CREATE INDEX IF NOT EXISTS "customer_placed_target_id_idx" ON "shop"."customer_placed" ("target_id");
CREATE TABLE IF NOT EXISTS "shop"."order" (
    "order_id" TEXT PRIMARY KEY,
    "total" NUMERIC,
    "placed_at" TIMESTAMP WITH TIME ZONE NOT NULL,
    "ship_to" JSONB NOT NULL
);
CREATE TABLE IF NOT EXISTS "shop"."order_contains" (
    "source_id" TEXT NOT NULL,
    "target_id" TEXT NOT NULL,
    PRIMARY KEY ("source_id", "target_id")
);
CREATE INDEX IF NOT EXISTS "order_contains_target_id_idx" ON "shop"."order_contains" ("target_id");
CREATE TABLE IF NOT EXISTS "shop"."product" (
    "product_id" TEXT PRIMARY KEY,
    "title" TEXT
);
CREATE TABLE IF NOT EXISTS "shop"."category" (
    "category_id" TEXT PRIMARY KEY,
    "title" TEXT,
    "part_of_id" TEXT
);
CREATE INDEX IF NOT EXISTS "category_part_of_id_idx" ON "shop"."category" ("part_of_id");
