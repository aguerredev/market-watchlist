SELECT trading_date, closing_price
FROM daily_closing_prices
WHERE ticker = ?
  AND exchange = ?
  AND currency = ?
ORDER BY trading_date;