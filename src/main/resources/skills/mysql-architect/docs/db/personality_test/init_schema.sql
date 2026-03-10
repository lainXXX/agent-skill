/*
MySQL 数据库初始化脚本 - 人格测试系统

说明：创建 personality_test 数据库，包含用户表、人格类型表、题库表、测试记录表、测试结果表
创建时间：2026-01-16
*/

-- ---------------------------------------------------------
-- 1. 创建并使用数据库
-- ---------------------------------------------------------
CREATE DATABASE IF NOT EXISTS `personality_test`
DEFAULT CHARACTER SET utf8mb4
COLLATE utf8mb4_general_ci;

USE `personality_test`;


-- ---------------------------------------------------------
-- 2. 创建用户信息表 (Table: users)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `users`;
CREATE TABLE `users` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `username` VARCHAR(50) NOT NULL COMMENT '用户名',
    `email` VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    `mobile` VARCHAR(20) DEFAULT NULL COMMENT '手机号',
    `gender` TINYINT(1) DEFAULT 1 COMMENT '性别: 1-男, 2-女, 3-其他',
    `birth_year` INT DEFAULT NULL COMMENT '出生年份',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-正常, 0-禁用',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    INDEX `idx_email` (`email`),
    INDEX `idx_mobile` (`mobile`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户信息表';


-- ---------------------------------------------------------
-- 3. 创建人格类型定义表 (Table: personality_types)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `personality_types`;
CREATE TABLE `personality_types` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `type_code` VARCHAR(10) NOT NULL COMMENT '类型编码，如INTJ, ENFP',
    `type_name` VARCHAR(100) NOT NULL COMMENT '类型名称，如建筑师型',
    `dimension_ei` VARCHAR(10) DEFAULT NULL COMMENT '外向(E)/内向(I)',
    `dimension_sn` VARCHAR(10) DEFAULT NULL COMMENT '感觉(S)/直觉(N)',
    `dimension_tf` VARCHAR(10) DEFAULT NULL COMMENT '思考(T)/情感(F)',
    `dimension_jp` VARCHAR(10) DEFAULT NULL COMMENT '判断(J)/感知(P)',
    `description` TEXT COMMENT '类型描述',
    `keywords` VARCHAR(500) DEFAULT NULL COMMENT '关键词，用逗号分隔',
    `sort_order` INT DEFAULT 0 COMMENT '排序序号',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_type_code` (`type_code`),
    INDEX `idx_dimension` (`dimension_ei`, `dimension_sn`, `dimension_tf`, `dimension_jp`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人格类型定义表(MBTI 16型)';


-- ---------------------------------------------------------
-- 4. 创建测试题库表 (Table: questions)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `questions`;
CREATE TABLE `questions` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `question_text` VARCHAR(500) NOT NULL COMMENT '题目内容',
    `dimension` VARCHAR(10) NOT NULL COMMENT '测试维度: EI/SN/TF/JP',
    `direction` TINYINT(1) DEFAULT 1 COMMENT '方向: 1-正向, 0-反向',
    `option_a` VARCHAR(200) NOT NULL COMMENT '选项A内容',
    `option_b` VARCHAR(200) NOT NULL COMMENT '选项B内容',
    `score_a` TINYINT DEFAULT 1 COMMENT '选项A得分',
    `score_b` TINYINT DEFAULT 0 COMMENT '选项B得分',
    `category` VARCHAR(50) DEFAULT NULL COMMENT '题目分类',
    `difficulty` TINYINT DEFAULT 1 COMMENT '难度等级: 1-简单, 2-中等, 3-困难',
    `sort_order` INT DEFAULT 0 COMMENT '排序序号',
    `status` TINYINT(1) DEFAULT 1 COMMENT '状态: 1-启用, 0-禁用',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_dimension` (`dimension`),
    INDEX `idx_category` (`category`),
    INDEX `idx_status` (`status`, `sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试题库表';


-- ---------------------------------------------------------
-- 5. 创建测试记录表 (Table: test_records)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `test_records`;
CREATE TABLE `test_records` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 users.id',
    `test_type` VARCHAR(50) DEFAULT 'MBTI' COMMENT '测试类型',
    `start_time` DATETIME DEFAULT NULL COMMENT '开始时间',
    `end_time` DATETIME DEFAULT NULL COMMENT '结束时间',
    `duration_seconds` INT DEFAULT NULL COMMENT '用时(秒)',
    `total_questions` INT DEFAULT 0 COMMENT '总题目数',
    `answered_questions` INT DEFAULT 0 COMMENT '已答题目数',
    `status` VARCHAR(20) DEFAULT 'in_progress' COMMENT '状态: in_progress-进行中, completed-已完成, abandoned-已放弃',
    `ip_address` VARCHAR(50) DEFAULT NULL COMMENT 'IP地址',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_user_id` (`user_id`),
    INDEX `idx_test_type` (`test_type`),
    INDEX `idx_status` (`status`),
    INDEX `idx_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试记录表';


-- ---------------------------------------------------------
-- 6. 创建测试结果表 (Table: test_results)
-- ---------------------------------------------------------
DROP TABLE IF EXISTS `test_results`;
CREATE TABLE `test_results` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT COMMENT '主键ID',
    `test_record_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 test_records.id',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 users.id',
    `personality_type_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 personality_types.id',
    `type_code` VARCHAR(10) NOT NULL COMMENT '类型编码',
    `score_ei` INT DEFAULT 0 COMMENT 'EI维度得分',
    `score_sn` INT DEFAULT 0 COMMENT 'SN维度得分',
    `score_tf` INT DEFAULT 0 COMMENT 'TF维度得分',
    `score_jp` INT DEFAULT 0 COMMENT 'JP维度得分',
    `result_details` JSON DEFAULT NULL COMMENT '详细结果(JSON格式)',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    -- 索引定义
    PRIMARY KEY (`id`),
    INDEX `idx_test_record_id` (`test_record_id`),
    INDEX `idx_user_id` (`user_id`),
    INDEX `idx_type_code` (`type_code`),
    INDEX `idx_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试结果表';


-- ---------------------------------------------------------
-- 7. 插入MBTI 16种人格类型基础数据
-- ---------------------------------------------------------
INSERT INTO `personality_types` (`type_code`, `type_name`, `dimension_ei`, `dimension_sn`, `dimension_tf`, `dimension_jp`, `description`, `keywords`, `sort_order`) VALUES
('INTJ', '建筑师型', 'I', 'N', 'T', 'J', '富有想象力和战略性的思考者，一切皆在计划之中。', '战略,独立,理性,完美主义', 1),
('INTP', '逻辑学家型', 'I', 'N', 'T', 'P', '具有创新性的发明家，对知识有着止不住的渴望。', '好奇,分析,灵活,逻辑', 2),
('ENTJ', '指挥官型', 'E', 'N', 'T', 'J', '大胆、富有想象力且意志强大的领导者。', '领导,果断,战略,自信', 3),
('ENTP', '辩论家型', 'E', 'N', 'T', 'P', '聪明好奇的思考者，不愿抵挡智力挑战的诱惑。', '创新,灵活,辩论,机智', 4),
('INFJ', '提倡者型', 'I', 'N', 'F', 'J', '安静而神秘，鼓舞人心且不知疲倦的理想主义者。', '理想,洞察, empathetic,有原则', 5),
('INFP', '调停者型', 'I', 'N', 'F', 'P', '诗意,善良的利他主义者，总是热情地为正义事业提供帮助。', '理想,忠诚,适应, empathetic', 6),
('ENFJ', '主人公型', 'E', 'N', 'F', 'J', '有魅力和鼓舞人心的领袖，有使听众着迷的能力。', '魅力,领导,利他,敏感', 7),
('ENFP', '竞选者型', 'E', 'N', 'F', 'P', '热情,有创造力爱社交的自由人，总能找到理由微笑。', '热情,创意,社交,灵活', 8),
('ISTJ', '物流师型', 'I', 'S', 'T', 'J', '实际且注重事实的个人，可靠性不容怀疑。', '可靠,细节,传统,负责', 9),
('ISFJ', '守卫者型', 'I', 'S', 'F', 'J', '非常专注而温暖的守护者，时刻准备保护爱着的人们。', '保护,温暖,忠诚,细致', 10),
('ESTJ', '总经理型', 'E', 'S', 'T', 'J', '出色的管理者，在管理事情或人的时候无与伦比。', '管理,组织,务实,负责', 11),
('ESFJ', '执政官型', 'E', 'S', 'F', 'J', '极有同情心爱社交的人，总是热心提供帮助。', '社交,热心,合作,传统', 12),
('ISTP', '鉴赏家型', 'I', 'S', 'T', 'P', '大胆而实际的实验家，擅长使用各种工具。', '实用,灵活,分析,独立', 13),
('ISFP', '探险家型', 'I', 'S', 'F', 'P', '灵活有魅力的艺术家，时刻准备着探索和体验新事物。', '艺术,灵活,敏感,自发', 14),
('ESTP', '企业家型', 'E', 'S', 'T', 'P', '聪明精力充沛善于感知的人，享受活在边缘的生活。', '活力,实用,冒险,直接', 15),
('ESFP', '表演者型', 'E', 'S', 'F', 'P', '自发的、精力充沛而热情的表演者，生活在他们周围永不无聊。', '热情,社交,活力,乐观', 16);
