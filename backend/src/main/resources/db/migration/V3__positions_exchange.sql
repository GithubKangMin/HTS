ALTER TABLE positions_snapshots ADD COLUMN IF NOT EXISTS exchange VARCHAR(16);

UPDATE positions_snapshots
SET exchange = 'KRX'
WHERE exchange IS NULL;

ALTER TABLE positions_snapshots
ALTER COLUMN exchange SET NOT NULL;
