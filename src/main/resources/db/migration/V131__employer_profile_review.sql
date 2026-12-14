-- A complete business profile can enter the review queue without an attachment.
ALTER TABLE employer DROP CONSTRAINT employer_check1;
ALTER TABLE employer ADD CONSTRAINT employer_pending_profile CHECK (
    verification_status <> 'PENDING' OR
    (address IS NOT NULL AND contact_person IS NOT NULL AND contact_phone IS NOT NULL)
);
