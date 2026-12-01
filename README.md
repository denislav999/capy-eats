# Capy Eats

Capy Eats is a food-ordering application for the SoftUni Spring Advanced individual project. Customers order food for cash on delivery and review kitchens. Kitchen owners manage menus, incoming orders, and reviews.

## Features

| Customers | Kitchen owners |
| --- | --- |
| Browse kitchens and available dishes | Create, view, edit, and delete menu items |
| Add dishes to the cart and review the checkout total | Set delivery time and fee, and open or pause ordering |
| Create, edit, and delete saved delivery addresses | View incoming orders and their item quantities and totals |
| Place cash-on-delivery orders and view order history | Mark a new order as preparing or canceled |
| Edit personal information and view total spending | Confirm delivery and record cash collection |
| Create, edit, and delete their own kitchen reviews | View and delete reviews for their kitchen |

An order starts as **New**. The kitchen can move it to **Preparing** or **Canceled**. Once preparation starts, the next status is **Delivered**. Confirming delivery records the cash payment. Customer spending totals include delivered cash orders with a recorded payment. Admins can manage customer roles from **Profile → Manage users**.

## Tech stack

- **Java 17** and **Maven**
- **Spring Boot 3.4.0**, Spring MVC, Spring Security, and Bean Validation in the main app
- **Thymeleaf**, HTML, CSS, and JavaScript
- **Spring Data JPA**, Hibernate, and **MySQL**
- **Spring Cloud OpenFeign**, Spring Cache, and Spring Scheduling

The main app serves the Thymeleaf pages, handles authentication, and owns kitchen, menu, address, and order data. The [Capy Eats reviews service](https://github.com/denislav999/capy-eats-reviews) runs independently and owns review data. Both applications have separate MySQL databases and UUID primary keys. The main app hashes passwords with BCrypt.

## Integrations

The main app uses Feign to create, read, edit, and delete reviews over the reviews service's REST API. It resolves the author's current username and the kitchen's current name from its own database. Checkout uses cash on delivery.

Home shows all kitchens by default in Top Rated order, using average ratings from the reviews service. Newest also shows all kitchens, and Free Delivery shows kitchens with an unset or zero delivery fee, matching checkout. The main app shares one kitchen listing cache across Home requests. Kitchen registration, settings changes, and successful review changes invalidate it, and a fixed-delay job refreshes it every five minutes. A cron job runs daily at 03:00 Sofia time and cancels New orders more than 24 hours old. Configure the jobs with `kitchens.featured.refresh-delay` and `orders.stale-cancellation.cron`.

## Run locally

### Prerequisites

- JDK 17 or newer
- Maven
- A running MySQL server and database credentials with permission to create and update tables in the two schemas

### Setup

1. Clone both repositories into the same parent directory.

   ```bash
   git clone https://github.com/denislav999/capy-eats.git
   git clone https://github.com/denislav999/capy-eats-reviews.git
   ```

2. Create separate MySQL schemas using the MySQL client or your database IDE.

   ```sql
   CREATE DATABASE IF NOT EXISTS capy_eats_softuni CHARACTER SET utf8mb4;
   CREATE DATABASE IF NOT EXISTS `capy-eats-reviews` CHARACTER SET utf8mb4;
   ```

3. Start the reviews service in one terminal. Use your own MySQL credentials.

   ```bash
   cd capy-eats-reviews
   export SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3306/capy-eats-reviews'
   export SPRING_DATASOURCE_USERNAME='your_mysql_user'
   export SPRING_DATASOURCE_PASSWORD='your_mysql_password'
   mvn spring-boot:run
   ```

4. Start Capy Eats in another terminal.

   ```bash
   cd capy-eats
   export SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3306/capy_eats_softuni'
   export SPRING_DATASOURCE_USERNAME='your_mysql_user'
   export SPRING_DATASOURCE_PASSWORD='your_mysql_password'
   export REVIEWS_SERVICE_URL='http://localhost:8081'
   mvn spring-boot:run
   ```

5. Open [Capy Eats on port 8080](http://localhost:8080). The reviews API runs on port 8081. Hibernate creates the tables in the two fresh schemas.
6. To seed the first admin, register a customer, stop the main app, and restart it with `CAPYEATS_ADMIN_USERNAME` set to that username. Once the account has been promoted, remove the setting and sign in again.

For a clean evaluation run, use a fresh schema. An older development schema may still have a MySQL `order_status` enum that predates `DELIVERED`.

## Tests and coverage

Run `mvn test` from the main app project. The integration and HTTP tests use an in-memory H2 database and require no MySQL credentials. Maven also generates a JaCoCo coverage report.

## Demo walkthrough

1. **Kitchen owner.** Register at `/signup-kitchen`, sign in, and open **Kitchen Settings**. Set a delivery time and fee, then enable **Accept orders**. In **Menu**, add a dish and edit its name or price. Add and delete a second dish to demonstrate menu CRUD.
2. **Customer.** Register a separate account at `/signup` and sign in. Save a delivery address in **Profile → Addresses**, open the kitchen from the home page, and add an available dish to the cart. Complete checkout with **Cash on delivery** and check **Order History** for the new order.
3. **Kitchen owner.** Open **Kitchen Orders**. Find the order and save **Preparing**, then save **Delivered · cash collected**.
4. **Customer.** Reload **Order History** to see **Delivered**, then open **Profile** to confirm the amount appears in **Total Spent**.
5. **Customer.** Open a kitchen, post a review, and verify it appears below the menu. Use **Profile → My Reviews** to edit or delete it.
6. **Kitchen owner.** Open **Reviews** in the kitchen workspace to view and delete reviews for your kitchen.
7. **Admin.** Open **Manage users**, change another customer's role, and have that user sign in again to see their new permissions.
