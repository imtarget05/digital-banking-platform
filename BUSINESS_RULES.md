# Business rules

- Opening balances must be non-negative.
- Transfer amount must be positive and fit `numeric(19,2)`.
- Source and destination must differ and share a currency.
- Insufficient funds reject the transfer.
- Each completed transfer has equal/opposite debit and credit entries.
- Same idempotency key plus same payload returns original transfer. Changed payload returns 409.
- Customer identity is the validated JWT subject; account ownership is never derived from request-supplied `customerId`.
- Customers can access their own accounts and initiate transfers only from their own source account. Admin can inspect accounts and reconcile, but cannot initiate customer transfers.
- Per-transfer and daily limits are configuration values. Set them from approved policy; the default is the database numeric ceiling and is not a business recommendation.
- Each transfer is audited in the same database transaction. Reconciliation reports any transfer whose ledger lacks exactly one correctly signed debit and credit or whose entries do not sum to zero.
