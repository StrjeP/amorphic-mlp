# tidy-dates 1.5

**Security fix.** A very long input could keep the parser busy for ever. Text longer than 32 characters is now refused.
Everyone should upgrade from 1.4.

**Breaking changes**

- `Dates.parseIso(String)` is renamed to `Dates.readIso(String)`.
- `Dates.parse(String)` is renamed to `Dates.read(String)`.

**New**

- `Dates.read(String, DateOrder)` reads a date in the order you give: `DateOrder.DAY_FIRST` or `DateOrder.MONTH_FIRST`.
