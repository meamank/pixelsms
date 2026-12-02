package com.meamank.pixelsms.domain.parser

import com.meamank.pixelsms.domain.model.AccountType
import com.meamank.pixelsms.domain.model.MerchantCategory
import com.meamank.pixelsms.domain.model.TransactionType
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TransactionParserTest {
    private val parser = TransactionParser()

    @Test
    fun `hdfc sent from account debit`() {
        val result =
            parser.parse(
                "VM-HDFCBK-S",
                "Sent Rs.500.00 From HDFC Bank A/C x1234 To SWIGGY On 12/07/26 Ref 519912345678 Not You? Call 18002586161",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(500.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("1234")
        assertThat(result.merchantName).isEqualTo("SWIGGY")
        assertThat(result.bankName).isEqualTo("HDFC Bank")
        assertThat(result.referenceNumber).isEqualTo("519912345678")
        assertThat(result.merchantCategory).isEqualTo(MerchantCategory.FOOD)
    }

    @Test
    fun `icici upi debit`() {
        val result =
            parser.parse(
                "AD-ICICIB",
                "ICICI Bank Acct XX823 debited for Rs 4,500.00 on 15-Jul-26; PRIYA SHARMA credited. UPI:521912345678. Call 18002662 for dispute.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(4500.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("823")
        assertThat(result.bankName).isEqualTo("ICICI Bank")
        assertThat(result.merchantCategory).isEqualTo(MerchantCategory.TRANSFER)
    }

    @Test
    fun `sbi neft credit with balance`() {
        val result =
            parser.parse(
                "SBIINB",
                "Dear Customer, INR 25,000.00 credited to your A/c No XX4321 on 01/07/26 by NEFT Ref no CMS123456789. Avl Bal INR 45,230.50-SBI",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(25000.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
        assertThat(result.accountLast4).isEqualTo("4321")
        assertThat(result.balance).isEqualTo(45230.50)
        assertThat(result.referenceNumber).isEqualTo("CMS123456789")
        // "SBI" resolves to the canonical institution name so it can never
        // split into a second account card next to "State Bank of India".
        assertThat(result.bankName).isEqualTo("State Bank of India")
    }

    @Test
    fun `axis card spend`() {
        val result =
            parser.parse(
                "AX-AXISBK",
                "Spent Card no. XX5678 INR 1,299.00 12-07-26 19:20:11 AMAZON Avl Lmt INR 98,701.00 SMS BLOCK 5678 to 919951860002 - Axis Bank",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(1299.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("5678")
        assertThat(result.accountType).isEqualTo(AccountType.CREDIT_CARD)
        assertThat(result.bankName).isEqualTo("Axis Bank")
        assertThat(result.merchantCategory).isEqualTo(MerchantCategory.SHOPPING)
    }

    @Test
    fun `upi debit to vpa`() {
        val result =
            parser.parse(
                "VK-ICICIT",
                "Rs.250.00 debited from A/c XX9805 to VPA merchant@okicici on 20-07-26. Ref No 020520123456. Avl Bal Rs.5,000.25 - ICICI Bank.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(250.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.merchantName).isEqualTo("merchant@okicici")
        assertThat(result.accountLast4).isEqualTo("9805")
        assertThat(result.balance).isEqualTo(5000.25)
        assertThat(result.merchantCategory).isEqualTo(MerchantCategory.TRANSFER)
    }

    @Test
    fun `credit card payment received`() {
        val result =
            parser.parse(
                "KOTAKB",
                "Payment of Rs.10,000.00 received on your Kotak Credit Card xx4400 on 18-07-26. Available limit Rs.90,000.00.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(10000.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
        assertThat(result.accountLast4).isEqualTo("4400")
        assertThat(result.accountType).isEqualTo(AccountType.CREDIT_CARD)
        assertThat(result.bankName).isEqualTo("Kotak Mahindra Bank")
    }

    @Test
    fun `atm withdrawal`() {
        val result =
            parser.parse(
                "HDFCBK",
                "Rs.5000 withdrawn from HDFC Bank ATM from A/c XX1234 on 22-07-26. Avl Bal Rs.32,450.75",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(5000.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.balance).isEqualTo(32450.75)
    }

    @Test
    fun `atm withdrawal with ellipsis masked tail and Avlbal Amt balance`() {
        // BOB ATM shape: the tail is masked with dots ("...2871", not
        // "XX2871") and the balance is written "Avlbal Amt:Rs.X". The
        // trailing dispensing-failure advisory ("will be automatically
        // reversed") must neither veto the debit nor flip it to a credit.
        val result =
            parser.parse(
                "BOBTXN",
                "Rs.4500.00 withdrawn from A/c ...2871 at ATM TID 9QYyyyk47 Ref.3186 " +
                    "Avlbal Amt:Rs.6120.55(12-09-2026 14:05:09).In case your a/c is debited but cash is " +
                    "not dispensed from the ATM, the transaction will be automatically reversed within " +
                    "48 hours. TC apply. If not used by you, call 18005701-BOB",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(4500.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("2871")
        assertThat(result.balance).isEqualTo(6120.55)
        assertThat(result.accountType).isEqualTo(AccountType.SAVINGS)
        assertThat(result.bankName).isEqualTo("Bank of Baroda")
    }

    @Test
    fun `atm withdrawal with hyphen separated Avlbal Amt balance`() {
        // Same BOB ATM shape but the balance separator is a hyphen
        // ("Avlbal Amt-Rs.X"), another template in the wild. The balance
        // must still be read, not silently dropped.
        val result =
            parser.parse(
                "BOBSMS",
                "Rs.4500.00 withdrawn from A/c ...2871 at ATM TID 9QYyyyk47 Ref.3186 " +
                    "Avlbal Amt-Rs.9234.31",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(4500.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("2871")
        assertThat(result.balance).isEqualTo(9234.31)
    }

    @Test
    fun `single period before digits is never an ellipsis mask`() {
        // Only 2-3 dots read as an ellipsis mask. A single dot stays
        // punctuation, so a sentence period can never start a tail.
        val result =
            parser.parse(
                "BOBTXN",
                "Rs.900.00 debited from a/c .9021 today. Avl Bal Rs.100.00",
            )
        assertThat(result?.accountLast4).isNull()
    }

    @Test
    fun `salary credit with indian comma grouping`() {
        val result =
            parser.parse(
                "SBIBNK",
                "Your A/c XX0987 is credited with Rs.85,000.00 on 01-07-26 (Salary for Jun). Avl Bal: Rs.1,02,340.00",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(85000.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
        assertThat(result.balance).isEqualTo(102340.0)
    }

    @Test
    fun `uber maps to transportation`() {
        val result = parser.parse("HDFCBK", "Rs.230.00 paid to UBER India via UPI from A/c XX1111 on 12-07-26")
        assertThat(result).isNotNull()
        assertThat(result!!.merchantName).isEqualTo("UBER India")
        assertThat(result.merchantCategory).isEqualTo(MerchantCategory.TRANSPORTATION)
    }

    @Test
    fun `netflix maps to entertainment`() {
        val result = parser.parse("ICICIB", "Rs.649.00 debited from A/c XX2222 towards NETFLIX subscription on 01-07-26")
        assertThat(result).isNotNull()
        assertThat(result!!.merchantName).isEqualTo("NETFLIX subscription")
        assertThat(result.merchantCategory).isEqualTo(MerchantCategory.ENTERTAINMENT)
    }

    @Test
    fun `apollo maps to hospital`() {
        val result = parser.parse("AXISBK", "Rs.850.00 paid at APOLLO PHARMACY on 12-07-26 from A/c XX3333")
        assertThat(result).isNotNull()
        assertThat(result!!.merchantName).isEqualTo("APOLLO PHARMACY")
        assertThat(result.merchantCategory).isEqualTo(MerchantCategory.HOSPITAL)
    }

    @Test
    fun `zerodha maps to investment`() {
        val result = parser.parse("HDFCBK", "Rs.10,000.00 debited from A/c XX4444 towards ZERODHA mutual fund SIP")
        assertThat(result).isNotNull()
        assertThat(result!!.merchantCategory).isEqualTo(MerchantCategory.INVESTMENT)
    }

    @Test
    fun `electricity maps to utility bill`() {
        val result = parser.parse("PYTMPB", "Rs.1,540.00 paid towards ELECTRICITY bill for consumer 123456 via UPI")
        assertThat(result).isNotNull()
        assertThat(result!!.merchantCategory).isEqualTo(MerchantCategory.UTILITY_BILL)
    }

    @Test
    fun `otp message is not a transaction`() {
        val result = parser.parse("HDFCBK", "Your OTP is 482910 for txn of Rs.4,500 at Amazon. Do not share it with anyone.")
        assertThat(result).isNull()
    }

    @Test
    fun `promotional offer is not a transaction`() {
        val result = parser.parse("VM-OFFERS", "Flat 40% off up to Rs.100 on your first order. Order now! T&C apply.")
        assertThat(result).isNull()
    }

    @Test
    fun `credit without amount is not a transaction`() {
        val result = parser.parse("REWARDS", "Your account has been credited with reward points for your last purchase.")
        assertThat(result).isNull()
    }

    @Test
    fun `balance alert is not a transaction`() {
        val result = parser.parse("SBIBNK", "Avl Bal in A/c XX1234 is Rs.5,000.00 as on 20-07-26. Missed call to 09223766666 for balance.")
        assertThat(result).isNull()
    }

    // region SMS Organizer reference shapes

    @Test
    fun `dr suffix debit`() {
        val result = parser.parse("SBIBNK", "Rs.1,234.50 Dr. from A/c XX1234 on 10-11-26 Ref 123456789012")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(1234.50)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("1234")
    }

    @Test
    fun `cr suffix credit`() {
        val result = parser.parse("HDFCBK", "INR 5,000.00 Cr. to A/c XX4321 on 10-11-26 by UPI Ref 998877")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(5000.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
    }

    @Test
    fun `re prefix amount`() {
        val result = parser.parse("SBIBNK", "Re. 250 debited from A/c XX1234 for SMS charges on 10-11-26")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(250.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `atm cash withdrawal noun`() {
        val result = parser.parse("BOBATM", "ATM cash withdrawal of Rs.2,000 from A/c XX5678 on 10-11-26. Avl Bal Rs.8,500.00")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(2000.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `cash deposit noun`() {
        val result = parser.parse("HDFCBK", "Cash deposit of Rs.5,000 in A/c XX1111 on 10-11-26. Thank you.")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(5000.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
    }

    @Test
    fun `card used for amount`() {
        val result =
            parser.parse(
                "HDFCBK",
                "Your HDFC Bank Credit Card XX1234 has been used for Rs.1,299 at AMAZON on 10-11-26.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(1299.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountType).isEqualTo(AccountType.CREDIT_CARD)
    }

    @Test
    fun `card swiped`() {
        val result = parser.parse("ICICIB", "Your card was swiped for Rs.750 at BIGBAZAAR on 10-11-26.")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(750.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `verbless card txn of amount`() {
        val result = parser.parse("ICICIB", "Txn of INR 499 on your ICICI Bank Credit Card at FLIPKART on 10-11-26.")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(499.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `reversed debit is a credit`() {
        val result = parser.parse("HDFCBK", "Your txn of Rs.500 at SWIGGY on 09-11-26 has been reversed. Ref 776655.")
        assertThat(result).isNotNull()
        assertThat(result!!.type).isEqualTo(TransactionType.CREDIT)
    }

    @Test
    fun `transferred to your account is a credit`() {
        val result = parser.parse("ICICIB", "Rs.2,500.00 transferred to your account XX1234 on 10-11-26 by NEFT.")
        assertThat(result).isNotNull()
        assertThat(result!!.type).isEqualTo(TransactionType.CREDIT)
    }

    @Test
    fun `transferred to a merchant is a debit`() {
        val result = parser.parse("ICICIB", "You have transferred Rs.2,500 to RAHUL on 10-11-26 via UPI.")
        assertThat(result).isNotNull()
        assertThat(result!!.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `credit noun phrase is a credit`() {
        val result = parser.parse("AXISBK", "Credit of Rs.1,000.00 in your A/c XX9999 on 10-11-26 towards refund.")
        assertThat(result).isNotNull()
        assertThat(result!!.type).isEqualTo(TransactionType.CREDIT)
    }

    @Test
    fun `credit card bill payment stays a debit`() {
        val result = parser.parse("HDFCBK", "Payment of Rs.5,000 to your HDFC Bank Credit Card XX1234 is successful.")
        assertThat(result).isNotNull()
        assertThat(result!!.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `salary job spam is not a transaction`() {
        val result =
            parser.parse(
                "AD-Jumpre-S",
                "Hi Sir/Mam, Your meeting has been setup on Salary Rs39800, Working at home for meeting " +
                    "api.whatsapp.com/send?phone=917489060338 Jumpre",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `authorize a transfer request is not a transaction`() {
        val result =
            parser.parse(
                "JD-YESBNK-S",
                "Reminder\nAuthorize the transfer of INR 2,47,000.00 to your YES BANK Credit Card 4522 " +
                    "by clicking here: ccybl.in/YESBNK/MAky4MPFYV -YES BANK-YES BANK LTD",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `transfer upto a beneficiary limit is not a transaction`() {
        val result =
            parser.parse(
                "JM-SBYONO-S",
                "Beneficiary Saurabh Kumar has been activated. You can now transfer upto Rs. 5 lacs to this " +
                    "beneficiary during the cooling period of 4 days. YONO, SBI",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `credit card due reminder is not a transaction`() {
        val result =
            parser.parse(
                "AD-ICICIT-S",
                "Pay Total Due of Rs 5,921.83 or Minimum Due Rs 3,270.00 by 20-Sep-25 for ICICI Bank Credit " +
                    "Card XX7006. Delayed/No payments are reported to Credit Bureaus.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `generated card statement is not a transaction`() {
        val result =
            parser.parse(
                "AX-AXISBK-S",
                "Your statement for Axis Bank Credit Card no. XX9444 is generated.\n" +
                    "Due on: 04-04-26\nTotal amt: INR  Cr. 1039.00\nMin amt due: INR   0.00\n" +
                    "Pay at axis.bank.in/ccpaynow",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `data usage alert is not a transaction`() {
        val result =
            parser.parse(
                "JD-JioPay-S",
                "DATA Usage Alert!\n50% of available data used as on 16-Sep-25 18:49 !\nJio Number : 7011724367\n" +
                    "Total Data quota as per plan : 2 GB \nBalance Data quota : 972.58 MB \n" +
                    "Plan Name : Rs 189_28D_2GB \nValidity : 09-Oct-25 08:45",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `recharge pack promotion is not a transaction`() {
        val result =
            parser.parse(
                "AD-AIRTEL-S",
                "Dear Airtel Customer,   Stay connected with our best value recharge packs!\n\n" +
                    "Recharge with the pack that suits you: https://tiny.airtel.in/CR-Pre \n\n" +
                    "1. ₹199 - Calls : Unlimited | Data : 2GB | SMS : 100/day | Validity : 28 days\n" +
                    "2. ₹349 - Calls : Unlimited | Data : Unlimited 5G + 2GB/day | Validity : 28 days",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `cashback that will reflect later is not a transaction`() {
        val result =
            parser.parse(
                "JK-AXISBK-S",
                "Congratulations!\nCashback of INR 6.00 earned in September on Flipkart Axis Bank Credit Card " +
                    "no. XX9444 will reflect in your next statement. T&C apply.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `reversal request acknowledgement is not the reversal credit`() {
        val result =
            parser.parse(
                "VM-SBICRD-S",
                "Dear SBI Cardholder, your request for Reversal of Charges SR#1408426054544 of Rs.499.00 on card " +
                    "no. ending 12 has been processed successfully. Kindly click here to share your feedback.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `completed fee reversal remains a credit`() {
        val result =
            parser.parse(
                "VD-SBICRD-S",
                "Dear SBI Cardholder,as per SR No 1408426054544, Rs.499.00 has been reversed towards Annual Fee " +
                    "on 09/15/2025 for Card No XXXX12.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(499.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
    }

    @Test
    fun `cooling period guidance is not a transaction`() {
        val result =
            parser.parse(
                "JD-YESBNK-S",
                "Dear Customer, a cooling period limit of Rs. 5,000 is applicable for the first 24 hours. " +
                    "A UPI PIN is used for making payments and money gets deducted from your account.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `refund request on a credit balance is not a transaction`() {
        val result =
            parser.parse(
                "JD-AXISBK-S",
                "You have a credit balance of INR 725/- on your Axis Bank Credit Card no. XX9444. " +
                    "Call 18001035577 to place your refund request.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `failed transaction followed by reversal is not a transaction`() {
        val result =
            parser.parse(
                "JK-CBSSBI-S",
                "Dear SBI Customer, Rs.9000 debited from A/c.x6731 at SBI ATM S1BD012563001 on 28Aug26 " +
                    "Transaction Number 6051 failed due to technical reasons, reversal will be processed.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `biller receiving the user payment is a debit`() {
        val result =
            parser.parse(
                "AD-AIRTEL-S",
                "Hi Aman Kumar, we have received a payment of Rs. 4.00 for your Airtel Wi-Fi ID " +
                    "062147203263_dsl. To download the payment receipt, click https://digi.airtel.in",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(4.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `government fee receipt is a debit`() {
        val result =
            parser.parse(
                "JD-VAAHAN-S",
                "Your PUC certificate validity is 2027-11-12 and payment received for certificate " +
                    "is Rs. 120 (excluding GST). (MoRTH)",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(120.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `insurance premium receipt is a debit`() {
        val result =
            parser.parse(
                "AD-UIICIN-S",
                "Dear Customer, Thanks for choosing UIIC as your Insurance Provider. Received INR 10084 " +
                    "Receipt No 10121028425124793344 on 19/02/2026 for Private Car Vehicle insurance.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `broadband payment receipt with a long download link is a debit`() {
        val result =
            parser.parse(
                "AD-AIRBIL-S",
                "Hi Aman Kumar, we have received a payment of Rs. 4.00 for your Airtel Wi-Fi ID " +
                    "062147203263_dsl.\nTo download the payment receipt, click " +
                    "https://digi-api.airtel.in/raas/fetch?key=2f17e8306758fa93a4f2544cdc943bc1f1490cef45f9de12857c9b60720a2d31 " +
                    ". This receipt will be available to download for 7 days.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(4.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
    }

    @Test
    fun `short broadband receipt is a debit`() {
        val result =
            parser.parse(
                "AD-AIRBIL-S",
                "Hi, we've received Rs. 10 against your Airtel Wi-Fi 062147203263_dsl . Your services " +
                    "will resume within 1 hour. To download payment receipt, click https://digi.airtel.in",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(10.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
    }

    // region SBI UPI alerts (no currency marker)

    @Test
    fun `sbi upi debit without a currency marker parses`() {
        val result =
            parser.parse(
                "JD-SBIUPI-S",
                "Dear UPI user A/C X6731 debited by 110.00 on date 08Sep26 trf to OM SHREE BIKANER " +
                    "Refno 896890657098 If not u? call-1800111109 for other services-18001234-SBI",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(110.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("6731")
        assertThat(result.merchantName).isEqualTo("OM SHREE BIKANER")
        assertThat(result.bankName).isEqualTo("State Bank of India")
    }

    @Test
    fun `sbi upi credit without a currency marker parses`() {
        val result =
            parser.parse(
                "JD-SBIUPI-S",
                "Dear UPI user A/C X6731 credited with 5,000.00 on date 08Sep26 by NEFT " +
                    "Refno 896890657098 -SBI",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(5000.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
        assertThat(result.accountLast4).isEqualTo("6731")
    }

    @Test
    fun `sbi long masked account keeps its last four digits`() {
        val result =
            parser.parse(
                "JK-CBSSBI-S",
                "Dear Customer, Your A/C XXXXX246731 has a debit by NACH of Rs 1,000.00 on 05/11/26. " +
                    "Avl Bal Rs 74,094.20. Download YONO - SBI",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(1000.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("6731")
    }

    @Test
    fun `a phone number after account is never an account tail`() {
        val result =
            parser.parse(
                "JK-JIOHTT-S",
                "Yay! Super 1 Month is successfully activated on your JioHotstar account 7011724367. " +
                    "Amount paid: Rs.149.00. Next billing date: 4th September, 2026",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(149.0)
        assertThat(result.accountLast4).isNull()
    }

    @Test
    fun `every mask spelling of an account yields the same last four digits`() {
        val bodies =
            listOf(
                "Your A/C X6731 debit of Rs 100 on 05/11/26",
                "Your A/C XX6731 debit of Rs 100 on 05/11/26",
                "Your A/c: XXXX6731 debit of Rs 100 on 05/11/26",
                "Your A/c.x6731 debit of Rs 100 on 05/11/26",
                "Your A/C No. XXXXX246731 debit of Rs 100 on 05/11/26",
                "Your A/C XXXXXXXX6731 debit of Rs 100 on 05/11/26",
                "Your A/C XXXXXXXXXXXX6731 debit of Rs 100 on 05/11/26",
                "Your A/C ••••6731 debit of Rs 100 on 05/11/26",
                "Your A/C XXXX-6731 debit of Rs 100 on 05/11/26",
                "Your A/C XXXX 6731 debit of Rs 100 on 05/11/26",
                "Your A/C XXXX-XXXX-6731 debit of Rs 100 on 05/11/26",
                "Your A/C XXXX XXXX 6731 debit of Rs 100 on 05/11/26",
                "Your A/C ****/****/6731 debit of Rs 100 on 05/11/26",
                "Your A/C #6731 debit of Rs 100 on 05/11/26",
                "Your A/C ...6731 debit of Rs 100 on 05/11/26",
                "Your A/C ending 6731 debit of Rs 100 on 05/11/26",
                "Your A/C ending with 6731 debit of Rs 100 on 05/11/26",
                "Your A/C last 4 digits 6731 debit of Rs 100 on 05/11/26",
                "Your A/c No: 6731 debit of Rs 100 on 05/11/26",
                "Your account number 6731 debit of Rs 100 on 05/11/26",
            )
        for (body in bodies) {
            val result = parser.parse("SBIBNK", body)
            assertThat(result).isNotNull()
            assertThat(result!!.accountLast4).isEqualTo("6731")
        }
    }

    @Test
    fun `inline masked card number yields its tail not its bin`() {
        val result = parser.parse("ICICIB", "Your Credit Card 4375X9012 was debited Rs 500 on 05/11/26")
        assertThat(result).isNotNull()
        assertThat(result!!.accountLast4).isEqualTo("9012")
    }

    @Test
    fun `grouped masked card number yields its last group`() {
        val result =
            parser.parse("HDFCBK", "Your card 4315-81XX-XXXX-4001 was debited Rs 500 on 05/11/26")
        assertThat(result).isNotNull()
        assertThat(result!!.accountLast4).isEqualTo("4001")
    }

    // region unknown banks (generic, no per-bank regex)

    @Test
    fun `unknown bank reads a figure before its verb`() {
        val result =
            parser.parse(
                "ACMEBK",
                "ACMEBK: 1,250.00 debited from A/c 9988 on 12-07-26 at BIGSHOP",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(1250.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("9988")
        assertThat(result.bankName).isEqualTo("ACMEBK")
    }

    @Test
    fun `unknown bank reads a verb directly followed by its figure`() {
        val result =
            parser.parse(
                "ACMEBNK",
                "ACMEBNK A/c XX1234 Txn Debited 500.00 on 12-07-26",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(500.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("1234")
        assertThat(result.bankName).isEqualTo("ACMEBNK")
    }

    @Test
    fun `unknown bank credit with a connector parses`() {
        val result =
            parser.parse(
                "ACMEBK",
                "ACMEBK A/c XX4321 credited with 5,000.00 on 12-07-26",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(5000.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
        assertThat(result.accountLast4).isEqualTo("4321")
    }

    @Test
    fun `taken from your account is a debit`() {
        val result = parser.parse("ACMEBK", "Rs.500 taken from your account A/c XX1234 on 12-07-26")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(500.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("1234")
    }

    @Test
    fun `landed in your account is a credit`() {
        val result = parser.parse("ACMEBK", "500 has landed in your account XX4321 on 12-07-26")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(500.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
        assertThat(result.accountLast4).isEqualTo("4321")
    }

    @Test
    fun `labelled amount with a dr marker parses`() {
        val result = parser.parse("ACMEBK", "ACMEBK Txn Amt: 500.00 (Dr) on 12-07-26")
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(500.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.bankName).isEqualTo("ACMEBK")
    }

    @Test
    fun `unknown bank named in the body owns the account`() {
        val result =
            parser.parse(
                "ACME",
                "Acme Bank A/c XX1234 debited with 750.00 on 12-07-26",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(750.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("1234")
        assertThat(result.bankName).isEqualTo("Acme Bank")
    }

    @Test
    fun `unknown bank balance without a currency marker is read`() {
        val result =
            parser.parse(
                "ACMEBK",
                "A/c XX1234 debited by 500.00 on 12-07-26. Bal: 4,500.00",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(500.0)
        assertThat(result.balance).isEqualTo(4500.0)
    }

    @Test
    fun `unknown bank balance statement without a currency marker parses`() {
        val statement =
            parser.parseBalanceStatement(
                "ACMEBK",
                "Acme Bank A/c XX1234 Closing Balance 5,000.00 as on 12-07-26",
            )
        assertThat(statement).isNotNull()
        assertThat(statement!!.balance).isEqualTo(5000.0)
        assertThat(statement.accountLast4).isEqualTo("1234")
        assertThat(statement.bankName).isEqualTo("Acme Bank")
    }

    @Test
    fun `structural direction parses a verbless unknown bank alert`() {
        val result =
            parser.parse(
                "ACMEBK",
                "ACMEBK: 500.00 from A/c XX1234 on 12-07-26 at STORE",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(500.0)
        assertThat(result.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.accountLast4).isEqualTo("1234")
    }

    @Test
    fun `remittance phrase never mints a bank`() {
        val result =
            parser.parse(
                "JD-SBIUPI-S",
                "Dear UPI user A/C X6731 debited by 11,000.00 on date 03Sep26 trf to Bank " +
                    "Account XXX Refno 850236419427 If not u? call-1800111109 for other services-18001234-SBI",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.bankName).isNotEqualTo("Trf To Bank")
        assertThat(result.bankName).isEqualTo("State Bank of India")
        assertThat(result.accountLast4).isEqualTo("6731")
    }

    @Test
    fun `unknown bank otp with an amount is not a transaction`() {
        val result =
            parser.parse(
                "ACMEBK",
                "ACMEBK Your OTP is 482910 for transaction amount 5000. Do not share it with anyone.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `unknown bank promotional credit is not a transaction`() {
        val result =
            parser.parse(
                "ACMEBK",
                "ACMEBK Get 500 credited to your account instantly! Apply now. T&C apply.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `unknown bank offer headline is not a transaction`() {
        val result =
            parser.parse(
                "ACMEBK",
                "ACMEBK Offer: 500 credited to your account when you shop this weekend.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `unknown bank bill due without a currency marker is not a transaction`() {
        val result =
            parser.parse(
                "ACMEBK",
                "ACMEBK Payment of 500 due on 12-07-26 for your Credit Card XX1234.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `unknown bank transfer instruction is not a transaction`() {
        val result = parser.parse("ACMEBK", "ACMEBK Transfer 500 from A/c XX1234")
        assertThat(result).isNull()
    }

    // endregion

    @Test
    fun `card statement totals block is not a transaction`() {
        val result =
            parser.parse(
                "VM-HDFCBK-S",
                "HDFC Bank Credit Card XX5784 Statement:\n" +
                    "Total due: Rs.2,952.00\nMin.due: Rs.2,772.00\nPay by 11-01-2026\n" +
                    "View: https://hdfcbk.io/HDFCBK/v/DR3Ihe",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `credit card payment with a due footer stays a credit`() {
        val result =
            parser.parse(
                "JD-YESBNK-S",
                "An amount of INR 198 received on your YES BANK Credit Card ending from UPI CR ADJ " +
                    "612633580 on 13-05-26. Current Total Amount Due is INR 316.16 and Min Amount Due INR 200",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.amount).isEqualTo(198.0)
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
    }

    @Test
    fun `funds awaiting consent are not a transaction`() {
        val result =
            parser.parse(
                "VM-YESBNK-S",
                "Service Alert: Funds of INR 1,23,000.00 on YES BANK Credit Card ending 4522 are " +
                    "available and require consent to continue disbursement.",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `loyalty points credited by a connector are not a transaction`() {
        val result =
            parser.parse(
                "AD-KHADIM-S",
                "Thank you for shopping at JUPITER - ZERO MILE; your SOLEMATE account has been " +
                    "credited by 6 points. - Khadim India Ltd",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `reward points credited is not a transaction`() {
        val result =
            parser.parse(
                "JM-HDFCBK-S",
                "Reward Points Credited: 2500 To HDFC Bank Credit Card 5784 On 04/OCT/2025 Towards 10X " +
                    "CashPoints on Select MerchantsCheck Here: https://hdfcbk.io/HDFCBK/s/0qOpYnXv",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `cashback clawed back within a window is not a transaction`() {
        val result =
            parser.parse(
                "VD-HDFCBK-S",
                "Dear HDFC Bank Cardmember, Cashback, Instant Discount and Payback given upfront will be " +
                    "debited within 120 Days of Loan Preclosure",
            )
        assertThat(result).isNull()
    }

    @Test
    fun `ach dividend credits the account own institution not the remitter`() {
        val body =
            "NKGSB a/c X788 is CREDITED INR 173.50 on 04-06-2026 ACH Credit : STATE BANK OF INDIA : " +
                "2300176286.Clr bal is INR 101489.59.Not You? Call 18002671917"

        // The sender may be the co-op bank itself or an aggregator; the body's
        // own-account phrase must win either way.
        for (sender in listOf("AD-NKGSB-S", "NKGSB-BK", "AD-SBIN-S")) {
            val result = parser.parse(sender, body)
            assertThat(result).isNotNull()
            assertThat(result!!.amount).isEqualTo(173.5)
            assertThat(result.type).isEqualTo(TransactionType.CREDIT)
            assertThat(result.bankName).isEqualTo("NKGSB")
            assertThat(result.accountLast4).isEqualTo("788")
            assertThat(result.balance).isEqualTo(101489.59)
            assertThat(result.merchantName).isNull()
        }
    }

    @Test
    fun `ach remitter is never used when the own account is unnamed`() {
        val result =
            parser.parse(
                "AD-UNKN-S",
                "A/c X788 is CREDITED INR 173.50 on 04-06-2026 ACH Credit : STATE BANK OF INDIA : " +
                    "2300176286.Clr bal is INR 101489.59.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.bankName).isNull()
        assertThat(result.accountLast4).isEqualTo("788")
    }

    @Test
    fun `account descriptions before a slash never become an issuer`() {
        val result =
            parser.parse(
                "PAYROLL",
                "Salary a/c 1234 is credited with INR 50,000.00 on 01-06-2026. Clr bal INR 80,000.00.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.bankName).isNull()
        assertThat(result.type).isEqualTo(TransactionType.CREDIT)
    }

    @Test
    fun `curated own bank still beats an ach remitter`() {
        val result =
            parser.parse(
                "AD-SBIN-S",
                "HDFC Bank A/c XX1234 is credited with INR 500.00 on 04-06-2026 " +
                    "ACH Credit : STATE BANK OF INDIA : 2300176286.",
            )
        assertThat(result).isNotNull()
        assertThat(result!!.bankName).isEqualTo("HDFC Bank")
        assertThat(result.accountLast4).isEqualTo("1234")
    }

    // endregion
}
