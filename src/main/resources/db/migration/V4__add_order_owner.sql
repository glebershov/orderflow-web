ALTER TABLE orders ADD COLUMN owner_username VARCHAR(100);
CREATE INDEX orders_owner_username_id_idx ON orders (owner_username, id);
