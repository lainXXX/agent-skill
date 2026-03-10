/* 验证数据量 */

USE `personality_test`;

SELECT 'users' as table_name, COUNT(*) as row_count FROM users
UNION ALL
SELECT 'personality_types', COUNT(*) FROM personality_types
UNION ALL
SELECT 'questions', COUNT(*) FROM questions
UNION ALL
SELECT 'test_records', COUNT(*) FROM test_records
UNION ALL
SELECT 'test_results', COUNT(*) FROM test_results;
