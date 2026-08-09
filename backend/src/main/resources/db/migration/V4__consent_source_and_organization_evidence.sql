-- Consent source records and the referenced custodian organizations are generated evidence for
-- every synthetic package. Extend existing consent scopes so seeded and upgraded exchanges remain
-- valid when those resources are appended to their Bundles.
UPDATE consents
SET resource_types = resource_types || ',DocumentReference'
WHERE resource_types NOT LIKE '%DocumentReference%';

UPDATE transfers
SET resource_types = resource_types || ',DocumentReference'
WHERE resource_types NOT LIKE '%DocumentReference%';

UPDATE consents
SET resource_types = resource_types || ',Organization'
WHERE resource_types NOT LIKE '%Organization%';

UPDATE transfers
SET resource_types = resource_types || ',Organization'
WHERE resource_types NOT LIKE '%Organization%';
