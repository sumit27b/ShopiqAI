-- Category-agnostic catalogue (contract category-model.md, section 2).
-- Products gain a category and a JSONB attribute map. The typed headphone spec columns are copied into the
-- map, then dropped together with their CHECK constraints.

ALTER TABLE products
    ADD COLUMN category   VARCHAR(40) NOT NULL DEFAULT 'headphones',
    ADD COLUMN attributes JSONB       NOT NULL DEFAULT '{}';

-- jsonb_strip_nulls removes the keys that have no value, so a missing key still means "no value".
UPDATE products SET attributes = jsonb_strip_nulls(jsonb_build_object(
    'headphone_type',    headphone_type,
    'wireless',          wireless,
    'anc',               anc,
    'battery_hours',     battery_hours,
    'weight_grams',      weight_grams,
    'foldable',          foldable,
    'bluetooth_version', bluetooth_version));

ALTER TABLE products DROP CONSTRAINT IF EXISTS products_battery_hours_check;
ALTER TABLE products DROP CONSTRAINT IF EXISTS products_weight_grams_check;

ALTER TABLE products
    DROP COLUMN headphone_type,
    DROP COLUMN wireless,
    DROP COLUMN anc,
    DROP COLUMN battery_hours,
    DROP COLUMN weight_grams,
    DROP COLUMN foldable,
    DROP COLUMN bluetooth_version;
