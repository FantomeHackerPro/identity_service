-- Migration I0 : Socle initial PostgreSQL (ASPEN Identity Service)
-- Les tables métier MVP (user_identity, user_contact, etc.) seront ajoutées dans les incréments suivants.

CREATE EXTENSION IF NOT EXISTS pgcrypto;
