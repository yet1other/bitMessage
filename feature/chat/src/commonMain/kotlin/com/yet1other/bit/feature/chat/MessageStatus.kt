package com.yet1other.bit.feature.chat

/**
 * The status of an own message; the UI maps each value to one icon (13-ui-coverage.md, status icon map).
 * [Queued] to [Delivered] come from the domain `DeliveryStatus` today. [Read] (read receipts) and [Failed]
 * (the Outbox time limit) are beyond the code until M4: only Preview components use them, and the mapper maps
 * the domain value 1:1 once `DeliveryStatus` has them.
 */
enum class MessageStatus { Queued, Sending, Sent, Delivered, Read, Failed }
