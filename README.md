# Restaurant Ordering System (JavaFX + Socket Server)

## Overview
This project is a **multi-module** restaurant ordering system implemented in Java 17 with **JavaFX** for the UI and a **TCP socket server** for real-time communication.

It includes three JavaFX clients:
- **Customer (tablet UI)**: browse menu, build a cart, place orders, and see order progress.
- **Kitchen (dashboard UI)**: staff view with order status lanes and live updates; supports **priority orders**.
- **Admin (menu + operations UI)**: manage menu items (including **price updates**) and monitor **all orders** with filtering and live status progression.

The **server** stores menu items and orders in memory and communicates using **JSON over a line-delimited TCP stream**.

## Architecture
### Modules
- `common`: shared domain models (`MenuItem`, `Order`, `OrderItem`, `OrderStatus`)
- `server`: TCP server, request handlers, order/menu management, broadcasts
- `customer`: JavaFX tablet application (ordering UI)
- `kitchen`: JavaFX dashboard application (kitchen UI)
- `admin`: JavaFX admin application (menu management + order monitoring)

### Networking model
The protocol uses two patterns:
1. **Request/response**: clients send a JSON object with `type` (and an internal `id`), server replies with a JSON response (including `requestId` so the client can match replies).
2. **Broadcast**: the server sends unsolicited JSON lines containing `broadcastType` and `data` to all connected clients.

## Server Commands (high level)
- `GET_MENU`: returns the current menu
- `PLACE_ORDER`: validates and registers an order, then broadcasts `NEW_ORDER`
- `GET_ORDERS`: returns orders (optionally filterable by status)
- `UPDATE_ORDER_STATUS`: kitchen advances an order, then broadcasts `ORDER_UPDATE`
- `ADD_MENU_ITEM`: admin adds a new menu item
- `UPDATE_MENU_ITEM`: admin updates existing fields such as **price**
- `TOGGLE_ITEM`: admin sets item availability

## Order progression
Orders move through an `OrderStatus` lifecycle:
`RECEIVED → PREPARING → READY → COMPLETED`
and can also be `CANCELLED`.

The kitchen advances status via `UPDATE_ORDER_STATUS`. The admin and customer update their UIs from server broadcasts.

## Images (Customer UI)
The customer menu cards can display real food images from the bundled resources. If an image is missing, the system can fall back to a programmatic placeholder generator (`ImageGenerator`).

## How to Run
1. Start the server:
   ```powershell
   .\gradlew.bat :server:run --no-daemon
   ```
2. Start any client(s):
   ```powershell
   .\gradlew.bat :customer:run --no-daemon
   .\gradlew.bat :kitchen:run --no-daemon
   .\gradlew.bat :admin:run --no-daemon
   ```

## Key Implementation Notes
- Shared models are in `common`.
- JSON is serialized/deserialized with Gson.
- Server uses per-client handlers plus a central `OrderManager`.
- Real-time updates are delivered by server broadcast messages.

## Repository Notes
- This repository intentionally excludes large or local-only files (Gradle build output, `.idea/`, and lecturer notes).

