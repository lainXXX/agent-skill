import sys
import os
# 引入已有的 db_manager 或脚本环境
from data_seeder import DataSeeder

def run():
    seeder = DataSeeder()
    conn = seeder.get_connection("shop_db")
    cursor = conn.cursor()

    # 1. 先造商户
    merchants = []
    for i in range(10):
        m_id = db.insert(cursor, "merchants", name=f"商户_{i}")
        merchants.append(m_id)

    # 2. 为每个商户造商品，并记住对应关系
    product_map = {} # {merchant_id: [p_ids]}
    for m_id in merchants:
        p_ids = []
        for j in range(5):
            p_id = db.insert(cursor, "products", merchant_id=m_id, name=f"商品_{m_id}_{j}")
            p_ids.append(p_id)
        product_map[m_id] = p_ids

    # 3. 造订单时，确保订单里的商品一定是该商户的（业务闭环）
    for _ in range(100):
        m_id = random.choice(merchants)
        p_id = random.choice(product_map[m_id]) # 核心逻辑：100% 正确
        db.insert(cursor, "orders", merchant_id=m_id, product_id=p_id)

if __name__ == "__main__":
    run()