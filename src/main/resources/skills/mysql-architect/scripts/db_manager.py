# -*- coding: utf-8 -*-
import sys
import os
import pymysql
import re
import argparse

# --- 1. Windows 编码与 Emoji 兼容性处理 ---
if sys.platform == 'win32':
    try:
        if hasattr(sys.stdout, 'reconfigure'):
            sys.stdout.reconfigure(encoding='utf-8')
            sys.stderr.reconfigure(encoding='utf-8')
        else:
            import io
            sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
            sys.stderr = io.TextIOWrapper(sys.stderr.buffer, encoding='utf-8')
    except Exception:
        pass

try:
    test_char = '✅'
    test_char.encode(sys.stdout.encoding)
    SUPPORTS_EMOJI = True
except (UnicodeEncodeError, AttributeError):
    SUPPORTS_EMOJI = False

SYMBOLS = {
    'success': '[OK]' if not SUPPORTS_EMOJI else '✅',
    'warning': '[WARN]' if not SUPPORTS_EMOJI else '⚠️',
    'error': '[ERROR]' if not SUPPORTS_EMOJI else '❌',
    'info': '[INFO]' if not SUPPORTS_EMOJI else 'ℹ️',
    'danger': '[DANGER]' if not SUPPORTS_EMOJI else '🚨',
    'exec': '[EXEC]' if not SUPPORTS_EMOJI else '🚀',
}

def safe_print(*args, **kwargs):
    try:
        print(*args, **kwargs)
    except UnicodeEncodeError:
        safe_args = [arg.encode('ascii', 'ignore').decode('ascii') if isinstance(arg, str) else arg for arg in args]
        print(*safe_args, **kwargs)

# --- 2. 动态环境加载 ---
def load_env():
    env_mode = os.getenv("APP_ENV", "local").lower()
    scripts_dir = os.path.dirname(os.path.abspath(__file__))
    env_dir = os.path.join(scripts_dir, 'env')
    target_file = os.path.join(env_dir, f".env.{env_mode}")

    if os.path.exists(target_file):
        with open(target_file, 'r', encoding='utf-8') as f:
            for line in f:
                line = line.strip()
                if not line or line.startswith('#'): continue
                if '=' in line:
                    key, value = line.split('=', 1)
                    if key.strip() not in os.environ:
                        os.environ[key.strip()] = value.strip()
        return env_mode
    return env_mode

CURRENT_MODE = load_env()

# --- 3. 核心执行逻辑 ---
def parse_sql(sql_content):
    """
    清理 SQL 字符串：移除注释并按分号分割语句
    """
    # 移除 /* ... */ 多行注释
    sql_content = re.sub(r'/\*.*?\*/', '', sql_content, flags=re.DOTALL)

    statements = []
    # 简单的分号分割逻辑（不处理字符串内部的分号，但在本工具场景下足够使用）
    raw_stmts = sql_content.split(';')

    for stmt in raw_stmts:
        stmt = stmt.strip()
        if not stmt: continue

        # 移除单行注释 (-- 或 #)
        lines = []
        for line in stmt.split('\n'):
            clean_line = re.sub(r'(--|#).*$', '', line).strip()
            if clean_line:
                lines.append(clean_line)

        if lines:
            statements.append(' '.join(lines))

    return statements

def execute(target_sql, db_name=None, is_file=False):
    """
    执行 SQL。target_sql 可以是文件路径，也可以是纯 SQL 字符串
    """
    mode_display = CURRENT_MODE.upper()
    db_host = os.getenv("DB_HOST", "localhost")
    db_port = int(os.getenv("DB_PORT", 3306))

    if CURRENT_MODE == 'prod':
        safe_print(f"{SYMBOLS['danger']} {SYMBOLS['danger']} [PROD] OPERATING ON: {db_host}")
    else:
        safe_print(f"{SYMBOLS['info']} [{mode_display}] Connecting to {db_host}...")

    # 读取内容
    if is_file:
        file_path = os.path.expanduser(target_sql)
        if not os.path.exists(file_path):
            safe_print(f"{SYMBOLS['error']} File not found: {file_path}")
            return
        safe_print(f"{SYMBOLS['info']} Reading from file: {file_path}")
        with open(file_path, 'r', encoding='utf-8') as f:
            content = f.read()
    else:
        content = target_sql

    statements = parse_sql(content)
    if not statements:
        safe_print(f"{SYMBOLS['warning']} No valid SQL statements found.")
        return

    config = {
        'host': db_host,
        'port': db_port,
        'user': os.getenv("DB_USER", "root"),
        'password': os.getenv("DB_PASS", ""),
        'database': db_name or os.getenv("DB_NAME"),
        'charset': 'utf8mb4',
        'autocommit': True,
        'cursorclass': pymysql.cursors.DictCursor
    }

    conn = None
    try:
        conn = pymysql.connect(**config)
        with conn.cursor() as cursor:
            safe_print(f"{SYMBOLS['exec']} Executing {len(statements)} statement(s)...")
            for i, stmt in enumerate(statements, 1):
                cursor.execute(stmt)
                # 打印预览
                preview = (stmt[:60] + '...') if len(stmt) > 60 else stmt
                safe_print(f"  [{i}/{len(statements)}] SUCCESS: {preview}")

        safe_print(f"{SYMBOLS['success']} All operations completed on [{mode_display}].")
    except Exception as e:
        safe_print(f"{SYMBOLS['error']} SQL Execution Failed:")
        safe_print(f"  Error: {e}")
        sys.exit(1)
    finally:
        if conn: conn.close()

# --- 4. 命令行入口 ---
def main():
    parser = argparse.ArgumentParser(description="MySQL Manager - 执行 SQL 文件或命令")

    # 互斥组：要么执行文件，要么执行字符串
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument('file', nargs='?', help='要执行的 SQL 文件路径')
    group.add_argument('-e', '--execute', help='直接执行 SQL 语句字符串')

    parser.add_argument('-d', '--database', help='指定数据库名称')

    # 兼容旧语法的逻辑：如果第一个参数不是以 '-' 开头且不是已知参数，视为文件
    args = parser.parse_args()

    if args.execute:
        execute(args.execute, db_name=args.database, is_file=False)
    else:
        execute(args.file, db_name=args.database, is_file=True)

if __name__ == "__main__":
    main()