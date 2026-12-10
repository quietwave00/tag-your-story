ALTER TABLE tag ADD (match_key VARCHAR2(255 CHAR));
UPDATE tag SET match_key = NVL(REGEXP_REPLACE(normalized_name, '[ -]', ''), normalized_name);
ALTER TABLE tag MODIFY (match_key NOT NULL);
CREATE INDEX idx_tag_match_key_status ON tag (match_key, status);
