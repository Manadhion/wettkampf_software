-- Historische Saisonmeldungen behalten ihre Mannschaft; der Stamm darf ohne Zuordnung bestehen.
ALTER TABLE schuetze ALTER COLUMN mannschaft_id DROP NOT NULL;
