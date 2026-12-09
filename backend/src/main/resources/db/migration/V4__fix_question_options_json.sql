-- V4: Fix malformed options_json on seeded Python question 1 (backslash-escaped quotes broke JSON.parse in MySQL)
-- Uses standard SQL doubled single quotes ('') so it is 100% portable across MySQL 8.0 and H2.

UPDATE questions
SET options_json = '["str(''42'')", "int(''42'')", "float(''42'')", "num(''42'')"]',
    correct_answer = 'int(''42'')'
WHERE id = 1;
