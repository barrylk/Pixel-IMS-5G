-- One row per phone. The id is a random number the app makes up for this vote only.
CREATE TABLE IF NOT EXISTS votes (
  id TEXT PRIMARY KEY,
  choice TEXT NOT NULL CHECK (choice IN ('yes', 'no', 'donate')),
  model TEXT NOT NULL,
  android TEXT NOT NULL,
  app TEXT NOT NULL,
  first_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS votes_first_at ON votes (first_at);

-- GitHub only reports running totals, so one snapshot per release and day makes the history.
CREATE TABLE IF NOT EXISTS downloads (
  day TEXT NOT NULL,
  tag TEXT NOT NULL,
  published TEXT NOT NULL,
  total INTEGER NOT NULL,
  seen_at TEXT NOT NULL,
  PRIMARY KEY (day, tag)
);
