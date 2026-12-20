SELECT trading_date
FROM daily_closing_prices
WHERE ticker = ?
  AND exchange = ?
  AND currency = ?
ORDER BY trading_date DESC
LIMIT 1;
