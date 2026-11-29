-- V2 protects terminal states; D also freezes the complete terminal representation.
-- No data rewrite: legacy query-only records remain readable.
CREATE FUNCTION terminal_payment_metadata_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.state <> 'PENDING' AND NEW IS DISTINCT FROM OLD THEN
        RAISE EXCEPTION 'immutable terminal operation metadata' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER payment_terminal_metadata BEFORE UPDATE ON payment
    FOR EACH ROW EXECUTE FUNCTION terminal_payment_metadata_guard();
CREATE TRIGGER refund_terminal_metadata BEFORE UPDATE ON refund
    FOR EACH ROW EXECUTE FUNCTION terminal_payment_metadata_guard();
