-- Wiremit Transfers Service - Sample Seed Data
-- At least 3 customers (4 seeded, including 1 with zero transfers for Query C),
-- 4 recipients (5 seeded), and 10 transfers (12 seeded) across statuses and dates.

INSERT INTO customers (id, full_name, email, phone, created_at) VALUES
    (1, 'Tendai Moyo',      'tendai.moyo@example.com',      '+263771234001', NOW() - INTERVAL '45 days'),
    (2, 'Rumbidzai Chikwanda', 'rumbi.chikwanda@example.com', '+263772345002', NOW() - INTERVAL '30 days'),
    (3, 'Farai Mutasa',     'farai.mutasa@example.com',     '+263773456003', NOW() - INTERVAL '20 days'),
    (4, 'Chipo Ndlovu',     'chipo.ndlovu@example.com',     '+263774567004', NOW() - INTERVAL '10 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO recipients (id, customer_id, full_name, phone_or_account, country, created_at) VALUES
    (1, 1, 'Nyasha Moyo',      '+263771900101', 'Zimbabwe',     NOW() - INTERVAL '40 days'),
    (2, 1, 'Tafadzwa Gumbo',   '+263772900102', 'Zimbabwe',     NOW() - INTERVAL '35 days'),
    (3, 2, 'Kudzai Dube',      '+2782900201',   'South Africa', NOW() - INTERVAL '28 days'),
    (4, 3, 'Rutendo Sibanda',  '+263774900301', 'Zimbabwe',     NOW() - INTERVAL '18 days'),
    (5, 4, 'Bongani Ncube',    '+263775900401', 'Zimbabwe',     NOW() - INTERVAL '9 days')
ON CONFLICT (id) DO NOTHING;

-- Transfers span current month, previous month, and >1 hour vs <1 hour PENDING states
INSERT INTO transfers (id, customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    -- Customer 1: Tendai Moyo (mix of statuses & dates)
    (1,  1, 1,  100.00,  3.00,  103.00, 'PAID',      DATE_TRUNC('month', NOW()) + INTERVAL '10 minutes'),
    (2,  1, 2,   50.00,  2.00,   52.00, 'PENDING',   NOW() - INTERVAL '3 hours'),
    (3,  1, 1,  250.00,  7.50,  257.50, 'PAID',      DATE_TRUNC('month', NOW()) - INTERVAL '12 days'),
    (4,  1, 2,   20.00,  2.00,   22.00, 'CANCELLED', NOW() - INTERVAL '2 days'),
    (5,  1, 1,  500.00, 15.00,  515.00, 'PENDING',   NOW() - INTERVAL '20 minutes'),

    -- Customer 2: Rumbidzai Chikwanda
    (6,  2, 3, 1000.00, 30.00, 1030.00, 'PAID',      DATE_TRUNC('month', NOW()) + INTERVAL '5 minutes'),
    (7,  2, 3,   66.67,  2.00,   68.67, 'PENDING',   NOW() - INTERVAL '5 hours'),
    (8,  2, 3,   10.00,  2.00,   12.00, 'FAILED',    DATE_TRUNC('month', NOW()) - INTERVAL '5 days'),
    (9,  2, 3,  150.00,  4.50,  154.50, 'PAID',      NOW() - INTERVAL '1 day'),

    -- Customer 3: Farai Mutasa
    (10, 3, 4,  300.00,  9.00,  309.00, 'PENDING',   NOW() - INTERVAL '90 minutes'),
    (11, 3, 4,   80.00,  2.40,   82.40, 'PAID',      DATE_TRUNC('month', NOW()) + INTERVAL '15 minutes'),
    (12, 3, 4,  200.00,  6.00,  206.00, 'FAILED',    NOW() - INTERVAL '4 days')
ON CONFLICT (id) DO NOTHING;

-- Advance sequences past seeded IDs so new API inserts do not collide
SELECT setval(pg_get_serial_sequence('customers', 'id'), COALESCE((SELECT MAX(id) FROM customers), 1), true);
SELECT setval(pg_get_serial_sequence('recipients', 'id'), COALESCE((SELECT MAX(id) FROM recipients), 1), true);
SELECT setval(pg_get_serial_sequence('transfers', 'id'), COALESCE((SELECT MAX(id) FROM transfers), 1), true);
