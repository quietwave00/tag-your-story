-- Apply once to an existing schema while the application is stopped.
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
DECLARE
    merge_count NUMBER;
BEGIN
    SELECT COUNT(*) INTO merge_count FROM tag
        WHERE status = 'MERGED' OR merged_into_tag_id IS NOT NULL;
    IF merge_count > 0 THEN
        raise_application_error(-20001, 'Resolve existing tag merges before dropping the merge target');
    END IF;
    EXECUTE IMMEDIATE 'ALTER TABLE tag DROP COLUMN merged_into_tag_id';
END;
/
