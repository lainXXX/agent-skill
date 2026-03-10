/* 查看各表示例数据 */

USE `personality_test`;

-- 用户示例
SELECT '=== Users Sample (5 rows) ===' as info;
SELECT id, username, email, mobile, gender, birth_year FROM users LIMIT 5;

-- 人格类型示例
SELECT '=== Personality Types Sample ===' as info;
SELECT id, type_code, type_name, dimension_ei, dimension_sn, dimension_tf, dimension_jp FROM personality_types LIMIT 5;

-- 题目示例
SELECT '=== Questions Sample (5 rows) ===' as info;
SELECT id, LEFT(question_text, 50) as question_text, dimension, category, difficulty FROM questions LIMIT 5;

-- 测试记录示例
SELECT '=== Test Records Sample (5 rows) ===' as info;
SELECT id, user_id, test_type, status, duration_seconds, created_at FROM test_records LIMIT 5;

-- 测试结果示例
SELECT '=== Test Results Sample (5 rows) ===' as info;
SELECT id, user_id, type_code, score_ei, score_sn, score_tf, score_jp FROM test_results LIMIT 5;
