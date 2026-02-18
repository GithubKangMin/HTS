CREATE TABLE IF NOT EXISTS orders (
    id BIGSERIAL PRIMARY KEY,
    order_id VARCHAR(32) NOT NULL UNIQUE,
    client_order_id VARCHAR(64) NOT NULL UNIQUE,
    symbol VARCHAR(20) NOT NULL,
    side VARCHAR(16) NOT NULL,
    qty BIGINT NOT NULL,
    filled_qty BIGINT NOT NULL,
    remain_qty BIGINT NOT NULL,
    avg_price NUMERIC(20,4),
    limit_price NUMERIC(20,4),
    price_type VARCHAR(16) NOT NULL,
    exchange VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    tif VARCHAR(20) NOT NULL,
    order_time TIMESTAMP WITH TIME ZONE NOT NULL,
    reason VARCHAR(500)
);
CREATE INDEX IF NOT EXISTS idx_orders_order_time ON orders(order_time);
CREATE UNIQUE INDEX IF NOT EXISTS idx_orders_client_order_id ON orders(client_order_id);

CREATE TABLE IF NOT EXISTS order_events (
    id BIGSERIAL PRIMARY KEY,
    order_id VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL,
    filled_qty BIGINT NOT NULL,
    remain_qty BIGINT NOT NULL,
    avg_price NUMERIC(20,4),
    reason VARCHAR(500),
    event_time TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_order_events_order_id ON order_events(order_id);
CREATE INDEX IF NOT EXISTS idx_order_events_order_time ON order_events(event_time);

CREATE TABLE IF NOT EXISTS fills (
    id BIGSERIAL PRIMARY KEY,
    order_id VARCHAR(32) NOT NULL,
    symbol VARCHAR(20) NOT NULL,
    fill_qty BIGINT NOT NULL,
    fill_price NUMERIC(20,4) NOT NULL,
    fill_time TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_fills_fill_time ON fills(fill_time);

CREATE TABLE IF NOT EXISTS positions_snapshots (
    id BIGSERIAL PRIMARY KEY,
    symbol VARCHAR(20) NOT NULL,
    name VARCHAR(60) NOT NULL,
    qty BIGINT NOT NULL,
    tradable_qty BIGINT NOT NULL,
    avg_cost DOUBLE PRECISION NOT NULL,
    pnl DOUBLE PRECISION NOT NULL,
    pnl_rate DOUBLE PRECISION NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_positions_created_at ON positions_snapshots(created_at);

CREATE TABLE IF NOT EXISTS balance_snapshots (
    id BIGSERIAL PRIMARY KEY,
    total_asset DOUBLE PRECISION NOT NULL,
    total_pnl DOUBLE PRECISION NOT NULL,
    cash DOUBLE PRECISION NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_balance_created_at ON balance_snapshots(created_at);

CREATE TABLE IF NOT EXISTS condition_subscriptions (
    id BIGSERIAL PRIMARY KEY,
    condition_seq VARCHAR(12) NOT NULL UNIQUE,
    active BOOLEAN NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_condition_seq ON condition_subscriptions(condition_seq);

CREATE TABLE IF NOT EXISTS alerts (
    id BIGSERIAL PRIMARY KEY,
    channel VARCHAR(20) NOT NULL,
    level VARCHAR(20) NOT NULL,
    message VARCHAR(2000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_alerts_created_at ON alerts(created_at);

CREATE TABLE IF NOT EXISTS risk_policies (
    id BIGSERIAL PRIMARY KEY,
    max_order_amount DOUBLE PRECISION NOT NULL,
    max_daily_loss_pct DOUBLE PRECISION NOT NULL,
    max_position_pct DOUBLE PRECISION NOT NULL,
    require_confirm BOOLEAN NOT NULL,
    kill_switch BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS layout_profiles (
    id BIGSERIAL PRIMARY KEY,
    profile_name VARCHAR(100) NOT NULL UNIQUE,
    layout_json VARCHAR(20000) NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGSERIAL PRIMARY KEY,
    category VARCHAR(40) NOT NULL,
    action VARCHAR(60) NOT NULL,
    detail VARCHAR(5000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_audit_created_at ON audit_logs(created_at);
