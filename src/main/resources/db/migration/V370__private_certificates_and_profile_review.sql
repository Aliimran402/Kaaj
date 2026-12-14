-- Older uploads have no private-issuer declaration. Keep them for account cleanup;
-- only the two new types are visible to the application.
ALTER TABLE seeker_document DROP CONSTRAINT seeker_document_doc_type_check;
ALTER TABLE seeker_document ADD CONSTRAINT seeker_document_doc_type_check CHECK (doc_type IN (
    'DRIVING_LICENCE', 'TRAINING_CERT', 'VOCATIONAL_CERT', 'PRIVATE_TRAINING_CERT', 'PRIVATE_VOCATIONAL_CERT'
));

-- Retired uploads cannot be retried. Release their keys and remove obsolete renewal reminders.
UPDATE seeker_document SET upload_key = NULL
WHERE upload_key IS NOT NULL AND doc_type IN ('DRIVING_LICENCE', 'TRAINING_CERT', 'VOCATIONAL_CERT');
DELETE FROM notification n USING seeker_document d
WHERE n.type = 'DOCUMENT_EXPIRING' AND n.params->>'documentId' = d.id::text
  AND d.doc_type IN ('DRIVING_LICENCE', 'TRAINING_CERT', 'VOCATIONAL_CERT');

-- The embedding sweep rebuilds vectors that previously included retired documents.
DELETE FROM profile_embedding p WHERE EXISTS (
    SELECT 1 FROM seeker_document d WHERE d.user_id = p.user_id AND d.status = 'VERIFIED'
);
DELETE FROM job_embedding e USING job j WHERE e.job_id = j.id
    AND EXISTS (SELECT 1 FROM unnest(j.required_documents) code WHERE starts_with(code, 'DRIVING_'));
UPDATE job j SET required_documents = ARRAY(
    SELECT code FROM unnest(j.required_documents) WITH ORDINALITY AS req(code, position)
    WHERE NOT starts_with(code, 'DRIVING_') ORDER BY position
) WHERE EXISTS (SELECT 1 FROM unnest(j.required_documents) code WHERE starts_with(code, 'DRIVING_'));
