| SQLite column | Kotlin/JVM target | Notes |
| --- | --- | --- |
| INTEGER | `java.lang.Integer` |  |
| BIGINT | `java.lang.Long` |  |
| REAL | `java.lang.Double` |  |
| TEXT | `java.lang.String` |  |
| TEXT | `java.util.UUID` |  |
| TEXT | `java.time.Duration` |  |
| TEXT | `java.time.Period` |  |
| TEXT | `java.time.Year` |  |
| TEXT | `java.time.YearMonth` |  |
| TIME | `java.time.OffsetTime` |  |
| TIMESTAMP | `java.time.OffsetDateTime` |  |
| TEXT | `java.time.ZonedDateTime` |  |
| REAL | `java.math.BigInteger` | Integral values only. REAL can round large integers. Use exact storage when precision matters. |
| TEXT | `java.math.BigInteger` |  |
| BLOB | `byte[]` |  |
