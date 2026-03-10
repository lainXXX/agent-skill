# -*- coding: utf-8 -*-
"""
MySQL Data Seeder v3.5 - Metadata-Aware & Auto-Healing
功能：
1. 元数据感知：自动读取 DESCRIBE 和 UNIQUE INDEX 约束。
2. 自动截断：防止 VARCHAR/CHAR 数据过长报错。
3. 唯一性自愈：检测 UNIQUE 索引，自动为可能碰撞的值添加唯一后缀。
4. 高性能：支持分批次 (Batch) 插入，内存友好。
5. 安全性：移除 eval，改用正则解析。
"""

import sys
import os
import json
import pymysql
import re
import random
import argparse
from faker import Faker
from datetime import datetime

# --- 1. 环境加载 ---
def load_env():
    env_mode = os.getenv("APP_ENV", "local").lower()
    scripts_dir = os.path.dirname(os.path.abspath(__file__))
    env_dir = os.path.join(scripts_dir, 'env')
    target_file = os.path.join(env_dir, f".env.{env_mode}")
    if os.path.exists(target_file):
        with open(target_file, 'r', encoding='utf-8') as f:
            for line in f:
                if '=' in line and not line.strip().startswith('#'):
                    k, v = line.strip().split('=', 1)
                    if k.strip() not in os.environ: os.environ[k.strip()] = v.strip()
    return env_mode

load_env()

# --- 2. 元数据探测与自愈类 ---
class TableInspector:
    def __init__(self, cursor, table_name):
        self.table_name = table_name
        self.columns = {} # 存储字段约束
        self._inspect(cursor)

    def _inspect(self, cursor):
        """探测表结构和索引"""
        # 1. 获取基本列信息
        cursor.execute(f"DESCRIBE `{self.table_name}`")
        for row in cursor.fetchall():
            field = row['Field']
            col_type = row['Type'].lower()

            max_len = None
            match = re.search(r'\((\d+)\)', col_type)
            if match:
                max_len = int(match.group(1))

            self.columns[field] = {
                'type': col_type,
                'max_len': max_len,
                'is_unique': row['Key'] in ('PRI', 'UNI'),
                'is_nullable': row['Null'] == 'YES'
            }

        # 2. 获取复合唯一索引（可选扩展）
        # 这里主要针对单列唯一索引进行自动修复

    def heal(self, field_name, value, rule, row_index):
        """核心自愈逻辑"""
        col = self.columns.get(field_name)
        if not col or value is None:
            return value

        # 转换为字符串处理长度逻辑
        val_str = str(value)

        # 1. 唯一性冲突处理 (Unique Healing)
        # 如果是唯一索引字段，且生成规则不是 sequence/uuid 等保证唯一的规则
        is_unique_rule = any(x in str(rule) for x in ['sequence', 'uuid4', 'concat'])
        if col['is_unique'] and not is_unique_rule:
            suffix = f"{row_index}"
            # 如果加上后缀会超长，先截断原值
            if col['max_len']:
                allowed_len = col['max_len'] - len(suffix) - 1
                if len(val_str) > allowed_len:
                    val_str = val_str[:allowed_len]
            value = f"{val_str}{suffix}"
            val_str = str(value)

        # 2. 长度超限处理 (Truncation)
        if col['max_len'] and len(val_str) > col['max_len']:
            value = val_str[:col['max_len']]

        return value

# --- 3. 核心造数类 ---
class DataSeeder:
    def __init__(self, dry_run=False):
        self.fake = Faker('zh_CN')
        self.dry_run = dry_run
        self.batch_size = 1000 # 默认每1000条执行一次插入

    def _call_faker_safe(self, method_name, args_str):
        """安全调用 Faker 方法，解析位置参数"""
        try:
            method = getattr(self.fake, method_name)
            if not args_str:
                return method()

            # 简单解析：pyint(1, 100) -> [1, 100]
            args = []
            for a in args_str.split(','):
                a = a.strip()
                if a.isdigit(): args.append(int(a))
                elif (a.startswith("'") and a.endswith("'")) or (a.startswith('"') and a.endswith('"')):
                    args.append(a[1:-1])
                else: args.append(a)
            return method(*args)
        except Exception as e:
            return f"Error:{method_name}"

    def generate_value(self, rule, row_index):
        """根据规则生成原始数据"""
        if isinstance(rule, list):
            return random.choice(rule)

        if not isinstance(rule, str):
            return rule

        # 1. 处理 sequence(n)
        if rule.startswith("sequence("):
            start = int(re.search(r'\d+', rule).group())
            return start + row_index

        # 2. 处理 concat(...)
        if rule.startswith("concat("):
            parts = re.findall(r'\'(.*?)\'|([^,\s()\'"]+\(.*?\))|([^,\s()\'"]+)', rule[7:-1])
            res = ""
            for p in parts:
                p_val = p[0] or p[1] or p[2]
                if p[0]: # 字符串常量
                    res += p_val
                else: # 函数或方法
                    res += str(self.generate_value(p_val, row_index))
            return res

        # 3. 处理 uuid4
        if rule == "uuid4":
            import uuid
            return str(uuid.uuid4())

        # 4. 处理带参数的 Faker 方法: random_int(1, 10)
        match = re.match(r'(\w+)\((.*)\)', rule)
        if match:
            return self._call_faker_safe(match.group(1), match.group(2))

        # 5. 处理无参 Faker 方法: name, address
        try:
            return getattr(self.fake, rule)()
        except AttributeError:
            return rule # 视为固定字符串

    def run_task(self, config):
        table = config.get('table')
        db_name = config.get('database')
        count = config.get('count', 10)
        mapping = config.get('mapping', {})
        truncate = config.get('truncate', False)

        db_conf = {
            'host': os.getenv("DB_HOST", "localhost"),
            'port': int(os.getenv("DB_PORT", 3306)),
            'user': os.getenv("DB_USER", "root"),
            'password': os.getenv("DB_PASS", ""),
            'database': db_name,
            'charset': 'utf8mb4',
            'cursorclass': pymysql.cursors.DictCursor,
            'autocommit': True
        }

        try:
            conn = pymysql.connect(**db_conf)
            with conn.cursor() as cursor:
                # 初始化探测器
                inspector = TableInspector(cursor, table)

                if self.dry_run:
                    print(f"\n🔍 [DRY RUN] Table: {table} (Plan: {count} rows)")
                    for i in range(min(3, count)):
                        row_data = {}
                        for col, rule in mapping.items():
                            val = self.generate_value(rule, i)
                            row_data[col] = inspector.heal(col, val, rule, i)
                        print(f"   Row {i+1}: {row_data}")
                    return

                # 执行 Truncate
                if truncate:
                    cursor.execute("SET FOREIGN_KEY_CHECKS = 0")
                    cursor.execute(f"TRUNCATE TABLE `{table}`")
                    cursor.execute("SET FOREIGN_KEY_CHECKS = 1")
                    print(f"🚀 Table `{table}` truncated.")

                # 分批生成与插入
                columns = list(mapping.keys())
                col_names = ", ".join([f"`{c}`" for c in columns])
                placeholders = ", ".join(["%s"] * len(columns))
                sql = f"INSERT INTO `{table}` ({col_names}) VALUES ({placeholders})"

                data_batch = []
                for i in range(count):
                    row = []
                    for col in columns:
                        raw_val = self.generate_value(mapping[col], i)
                        healed_val = inspector.heal(col, raw_val, mapping[col], i)
                        row.append(healed_val)
                    data_batch.append(tuple(row))

                    # 达到 Batch Size 执行一次
                    if len(data_batch) >= self.batch_size:
                        cursor.executemany(sql, data_batch)
                        data_batch = []
                        print(f"   ..Progress: {i+1}/{count} rows")

                if data_batch:
                    cursor.executemany(sql, data_batch)

                print(f"✅ Success: {count} rows inserted into `{table}`.")

        except Exception as e:
            print(f"❌ Error in table `{table}`: {e}")
        finally:
            if 'conn' in locals(): conn.close()

# --- 4. 入口 ---
if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="MySQL Data Seeder v3.5")
    parser.get_default('dry_run')
    parser.add_argument('json_file', help='JSON config path')
    parser.add_argument('--dry-run', action='store_true', help='Preview data')
    args = parser.parse_args()

    seeder = DataSeeder(dry_run=args.dry_run)

    try:
        with open(args.json_file, 'r', encoding='utf-8') as f:
            tasks = json.load(f)
            if isinstance(tasks, dict): tasks = [tasks]
            for task in tasks:
                seeder.run_task(task)
    except Exception as e:
        print(f"❌ Failed to load config: {e}")