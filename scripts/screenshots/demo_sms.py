"""Clearly fake demo SMS for Hisab Sathi screenshots.

Every account number, amount and transaction ID below is made up. The message shapes
follow the parser test fixtures in parser-core/src/test, so the real parsers pick them
up. Nothing here comes from anyone's phone.

Each entry: (sender, days_ago, hour, body). Bodies may use {date} (dd/mm/yyyy) and
{dt} (dd/mm/yyyy HH:MM:SS), which capture.py fills in from days_ago.
"""

DEMO_SMS = [
    # Salary and income
    ("LAXMI_ALERT", 62, 10, "Dear Customer, Your #00001234 has been credited by NPR 85,000.00 on {date}. Remarks:SALARY CREDIT DEMO PVT LTD\n-Laxmi Sunrise"),
    ("LAXMI_ALERT", 31, 10, "Dear Customer, Your #00001234 has been credited by NPR 85,000.00 on {date}. Remarks:SALARY CREDIT DEMO PVT LTD\n-Laxmi Sunrise"),
    ("LAXMI_ALERT", 1, 10, "Dear Customer, Your #00001234 has been credited by NPR 85,000.00 on {date}. Remarks:SALARY CREDIT DEMO PVT LTD\n-Laxmi Sunrise"),
    ("NABIL_ALERT", 20, 15, "Dear Customer, your A/C XXXX0001 has been credited by NPR 12,500.00 on {date}. Available Bal: NPR 64,210.00."),

    # Monthly internet bill (shows up as a subscription)
    ("ESEWA_ALERT", 58, 19, "Payment Successful! You have paid NPR 1,500.00 to WorldLink Communications. Transaction ID: DEMO0000001."),
    ("ESEWA_ALERT", 28, 19, "Payment Successful! You have paid NPR 1,500.00 to WorldLink Communications. Transaction ID: DEMO0000002."),

    # Utilities and phone
    ("ESEWA_ALERT", 45, 9, "Payment Successful! You have paid NPR 1,822.00 to Nepal Electricity Authority. Transaction ID: DEMO0000003."),
    ("ESEWA_ALERT", 14, 9, "Payment Successful! You have paid NPR 1,640.00 to Nepal Electricity Authority. Transaction ID: DEMO0000004."),
    ("KHALTI_ALERT", 40, 8, "Payment Successful! You have paid NPR 500.00 to Ncell. Transaction ID: DEMO0000005."),
    ("KHALTI_ALERT", 9, 8, "Payment Successful! You have paid NPR 500.00 to Ncell. Transaction ID: DEMO0000006."),
    ("ESEWA_ALERT", 22, 11, "Payment Successful! You have paid NPR 650.00 to KUKL Water Bill. Transaction ID: DEMO0000007."),

    # Groceries, food, transport, shopping
    ("SBL_Alert", 55, 18, "Dear Customer, AC ###XXXX0002, NPR 4,230.00 withdrawn on {dt} for QR Payment to BHAT-BHATENI SUPERMARKET - demo"),
    ("SBL_Alert", 25, 18, "Dear Customer, AC ###XXXX0002, NPR 3,870.00 withdrawn on {dt} for QR Payment to BHAT-BHATENI SUPERMARKET - demo"),
    ("SBL_Alert", 3, 18, "Dear Customer, AC ###XXXX0002, NPR 2,960.00 withdrawn on {dt} for QR Payment to BHAT-BHATENI SUPERMARKET - demo"),
    ("ESEWA_ALERT", 50, 20, "Payment Successful! You have paid NPR 1,250.00 to Foodmandu. Transaction ID: DEMO0000008."),
    ("ESEWA_ALERT", 18, 20, "Payment Successful! You have paid NPR 980.00 to Foodmandu. Transaction ID: DEMO0000009."),
    ("ESEWA_ALERT", 2, 20, "Payment Successful! You have paid NPR 1,140.00 to Foodmandu. Transaction ID: DEMO0000010."),
    ("KHALTI_ALERT", 36, 9, "Payment Successful! You have paid NPR 320.00 to Pathao. Transaction ID: DEMO0000011."),
    ("KHALTI_ALERT", 12, 9, "Payment Successful! You have paid NPR 410.00 to Pathao. Transaction ID: DEMO0000012."),
    ("KHALTI_ALERT", 4, 9, "Payment Successful! You have paid NPR 285.00 to Pathao. Transaction ID: DEMO0000013."),
    ("SBL_Alert", 33, 13, "Dear Customer, AC ###XXXX0002, NPR 6,499.00 withdrawn on {dt} for QR Payment to DARAZ ONLINE SHOPPING - demo"),
    ("SBL_Alert", 7, 13, "Dear Customer, AC ###XXXX0002, NPR 760.00 withdrawn on {dt} for QR Payment to HIMALAYAN JAVA COFFEE - demo"),

    # Cash and transfers
    ("HBL_ALERT", 27, 12, "Dear Customer, your A/C XXXX0003 has been debited by NPR 5,000.00 at ATM on {date}."),
    ("HBL_ALERT", 6, 12, "Dear Customer, your A/C XXXX0003 has been debited by NPR 3,500.00 on {date}. Available Bal: NPR 41,500.00."),
    ("NABIL_ALERT", 16, 16, "Dear Customer, your A/C XXXX0001 has been debited by NPR 8,000.00 on {date}. Available Bal: NPR 56,210.00."),
    ("ESEWA_ALERT", 10, 17, "Congratulations! NPR 100.00 cashback has been credited to your eSewa wallet. Order ID: DEMO0000014."),
]
