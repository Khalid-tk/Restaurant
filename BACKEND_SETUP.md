# Backend Guide for Complete Beginners (Build From Scratch)

This is a **beginner-friendly** guide that explains how you would build the backend (server) from zero and how to run the whole system. It avoids jargon where possible and explains new words as you go.

---

## 0. Tiny glossary (read this first)

- **Backend / Server**: the “central brain” that stores the menu and orders and tells everyone what changed.
- **Client**: an app that connects to the server (customer tablet, kitchen screen, admin app).
- **Socket**: a connection between two programs over the network (like a phone call line).
- **TCP**: a reliable type of socket connection.
- **JSON**: a text format to send structured data, e.g. `{ \"type\": \"GET_MENU\" }`.
- **Line-delimited JSON**: we send **one JSON object per line**. Every message ends with Enter/newline.
- **Broadcast**: the server sends a message to **all connected clients** (for live updates).
- **Thread**: a “worker” that lets code run in parallel (so many clients can be handled at once).

---

## 1. What you are building

You are building a restaurant system with:
- a **server** that runs once (port `9090`)
- multiple **clients** (customer/kitchen/admin) that connect to it

The server must do 3 simple things:
1. **Remember** the menu and orders (in memory)
2. **Answer** client requests (like “give me the menu”)
3. **Push updates** (like “a new order arrived”) using broadcasts

---

## 2. What you need installed

### 2.1 Install Java 17

Install a **JDK 17** (Java Development Kit). This project is designed around Java 17.

### 2.2 Use the Gradle Wrapper (already in the project)

You do NOT need to install Gradle manually. The project includes:
- `gradlew.bat` (Windows)

This ensures everyone uses the same Gradle version.

---

## 3. Create the project structure (Gradle multi-module)

When starting from scratch, create the folder layout like this:

```
restaurant5/
├── settings.gradle
├── build.gradle
├── common/
├── server/
├── customer/
├── kitchen/
└── admin/
```

### 3.1 `settings.gradle` (lists all modules)

This file tells Gradle what modules exist. You include:
- `common`, `server`, `customer`, `kitchen`, `admin`

### 3.2 Root `build.gradle` (shared settings)

This file sets:
- Java version = **17**
- repositories (`mavenCentral()`)

---

## 4. Build the shared data model first (`common`)

Before you build networking, define the shared “shapes” of your data. This prevents confusion later.

You create these core classes:

- **MenuItem**: one item on the menu (Burger, Pizza, etc.)
  - id, name, category, price, description, imagePath, available
- **OrderItem**: one line inside an order (e.g. “2x Burger”, with optional notes)
  - menuItem, quantity, specialInstructions
- **Order**: a full order (table number + list of items + status)
  - orderId, tableNumber, items, status, createdAt, updatedAt, notes
- **OrderStatus**: allowed states
  - RECEIVED → PREPARING → READY → COMPLETED (+ CANCELLED)

Why this module exists:
- the server and all client apps share these same classes (so they agree on what “an order” means).

---

## 5. Backend design (simple picture)

Think of the backend like this:

- `RestaurantServer` = the doorman (accepts connections)
- `ClientHandler` = the waiter per customer (one per connected client)
- `OrderManager` = the kitchen notebook (stores menu/orders and can “announce” updates)

---

## 6. Implement the backend (server module)

### 6.1 `RestaurantServer` (accepts many clients)

What it does:
1. Opens port `9090`
2. Waits for someone to connect (`accept()`)
3. When a client connects, it creates a `ClientHandler` and runs it in a thread pool

Why threads are needed:
- If 3 devices connect (customer + kitchen + admin), you must handle them at the same time.

### 6.2 `ClientHandler` (talks to ONE connected client)

For each connected client it:
1. Reads **one line** from the socket
2. Treats that line as JSON
3. Looks at `type` and decides what to do
4. Sends back **one line** JSON response

It also registers for broadcasts:
- when it connects: `orderManager.subscribe(out)`
- when it disconnects: `orderManager.unsubscribe(out)`

### 6.3 `OrderManager` (shared state + broadcast)

This class holds:
- the menu (list of items)
- the orders (map of `orderId -> Order`)
- the connected client writers (for broadcasts)

Important beginner point:
- many `ClientHandler`s can call it at the same time, so the storage must be thread-safe.

---

## 7. How messages work (JSON protocol)

### 7.1 Rule: one JSON per line

Every message is one JSON object and ends with Enter/newline.

Example line:

```json
{ "type": "GET_MENU" }
```

### 7.2 Two kinds of messages

#### A) Request/Response (someone asks, server replies)

Client sends a request, server replies with:
- `success` true/false
- `data` when success
- `error` when failure

Clients also send an internal `id` and the server responds with `requestId` so the client can match replies.

#### B) Broadcast (server announces to everyone)

Server sends:
- `broadcastType`
- `data`

Broadcasts are used for live updates (new orders, status changes, menu updates).

---

## 8. Commands (what the server can do)

### 8.1 `GET_MENU`

Goal: a client asks “what’s on the menu?”

Request:

```json
{ "type": "GET_MENU" }
```

Response:
- list of menu items (with price + availability)

### 8.2 `PLACE_ORDER`

Goal: customer places an order.

Request:

```json
{
  "type": "PLACE_ORDER",
  "tableNumber": 3,
  "items": [
    { "menuItemId": "B1", "quantity": 2, "specialInstructions": "no onions" }
  ]
}
```

Server steps (simple):
1. check table number is valid
2. check each menu item exists and is available
3. create an `Order`
4. store it in `OrderManager`
5. broadcast `NEW_ORDER` so kitchen/admin see it immediately

### 8.3 `GET_ORDERS`

Goal: admin (or kitchen) asks for a list of orders, including older ones.

Requests:

```json
{ "type": "GET_ORDERS" }
```

or filter:

```json
{ "type": "GET_ORDERS", "status": "RECEIVED" }
```

### 8.4 `UPDATE_ORDER_STATUS`

Goal: kitchen changes order status (RECEIVED → PREPARING → READY → COMPLETED).

Request:

```json
{ "type": "UPDATE_ORDER_STATUS", "orderId": "A1B2C3D4", "status": "PREPARING" }
```

Server steps:
1. find the order
2. update its status
3. broadcast `ORDER_UPDATE` so customer + admin update their screens

### 8.5 `ADD_MENU_ITEM`

Goal: admin adds a new menu item.

Server steps:
1. create a new `MenuItem`
2. add it to the menu list
3. broadcast `MENU_UPDATED`

### 8.6 `UPDATE_MENU_ITEM` (important: price changes)

Goal: admin edits a menu item (usually changing the price).

Request:

```json
{ "type": "UPDATE_MENU_ITEM", "itemId": "B2", "itemPrice": 12.99 }
```

Server steps:
1. find the existing item
2. update its fields
3. broadcast `MENU_UPDATED` so customer screens can show the new price

### 8.7 `TOGGLE_ITEM`

Goal: admin makes an item available/unavailable.

Request:

```json
{ "type": "TOGGLE_ITEM", "itemId": "B1", "available": false }
```

---

## 9. How to run the whole system (step-by-step)

Open PowerShell in the project root:

```powershell
cd C:\Users\Hp\OneDrive\Desktop\restaurant5
```

### 9.1 Run the server first

```powershell
.\gradlew.bat :server:run --no-daemon
```

### 9.2 Run the apps (in separate terminals)

Customer:

```powershell
.\gradlew.bat :customer:run --no-daemon
```

Kitchen:

```powershell
.\gradlew.bat :kitchen:run --no-daemon
```

Admin:

```powershell
.\gradlew.bat :admin:run --no-daemon
```

---

## 10. Common beginner problems (and fixes)

### 10.1 “Address already in use: bind”

Meaning: the port `9090` is already being used (an old server is still running).

Fix:

```powershell
netstat -ano | findstr ":9090"
taskkill /PID <pid> /F
```

### 10.2 Windows file locking (Gradle `processResources` fails)

Meaning: Windows is refusing to delete files under `build/` because they are in use.

Fix pattern:
1. close the JavaFX app window
2. stop Java processes if needed
3. delete the module `build/` folder
4. run Gradle again



