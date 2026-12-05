# BestRecharge — Offer & Financial Calculation Specification

All monetary calculations are executed locally in **`com.bestrecharge.app.engine.CurrencyMath`**, **`DealCalculator`**, and **`RecommendationEngine`** using `BigDecimal` with `RoundingMode.HALF_UP` at 2 decimal places.

---

## 1. Formula Hierarchy

For a selected recharge plan with MRP $M$:

1. **Operator / Coupon Instant Discount ($D_{op}$)**:
   Applied if `originalMrp >= opOffer.minTransactionAmount` and offer is active & unexpired.
   $$\text{Subtotal} = \max(0, M - D_{op})$$

2. **Payment Instant Discount ($D_{pay}$)**:
   Applied when `payOffer.discountType` is `FLAT_DISCOUNT` or `OPERATOR_INSTANT`, subject to optional `maxCashback` cap.
   $$\text{Immediate Amount Payable} = \max(0, \text{Subtotal} - D_{pay})$$

3. **Guaranteed vs. Conditional Cashback**:
   - **Guaranteed Cashback ($C_g$)**: `FLAT_CASHBACK` where eligibility requirements pass (capped by `maxCashback` if $> 0$).
   - **Conditional Cashback ($C_p$)**: `UPTO_CASHBACK` or `SCRATCH_CARD` capped by `maxCashback`.
   - **Reward Points**: Tracked separately (`rewardPointsTitle`, `rewardPointsValue`); **never** deducted from fiat cost.

4. **Dual Effective Cost Metrics**:
   $$\text{Guaranteed Effective Cost} = \max(0, \text{Immediate Payable} - C_g)$$
   $$\text{Potential Effective Cost} = \max(0, \text{Guaranteed Effective Cost} - C_p)$$

5. **Per-Day Rate Metrics** (`validityDays > 0 ? validityDays : 1`):
   - `originalCostPerDay` $= M / \text{validityDays}$
   - `payableCostPerDay` $= \text{Immediate Payable} / \text{validityDays}$
   - `guaranteedCostPerDay` $= \text{Guaranteed Effective Cost} / \text{validityDays}$
   - `effectiveCostPerDay` $= \text{Potential Effective Cost} / \text{validityDays}$

---

## 2. Stacking & Mutual Exclusion Rules

- **Allowed Stack**: One `OPERATOR` (or `COUPON_CODE`) offer + at most one `UPI`/`WALLET`/`BANK_CARD` payment offer (if `isStackableWithOperator == true` on both) + non-monetary `REWARD`.
- **Forbidden Stack**: Two external payment offers (e.g., Paytm UPI + BHIM UPI) are **never** summed together for the same transaction. Offers with `isStackableWithOperator == false` (such as bank-card promotions that exclude operator discounts) are evaluated standalone.

---

## 3. Expiry & Eligibility Guards

- Dates are parsed with `java.time.LocalDate` (`YYYY-MM-DD`). Any expiry strictly earlier than `LocalDate.now()` is rejected.
- `UserPreferences` enforces installed payment apps (`PAYTM`, `BHIM`, `PHONEPE`, `GPAY`, `AMAZONPAY`), `isPaytmNewOrInactive60d`, `isBhimNewUser`, `isPhonePeNewUser`, and `hasRupayCreditCard`. Uninstalled or ineligible offers are excluded.
