CREATE TABLE products (
    id BIGINT PRIMARY KEY,
    name TEXT NOT NULL,
    amount INTEGER NOT NULL,
    price NUMERIC(12,2) NOT NULL CHECK (price >= 0)
);
