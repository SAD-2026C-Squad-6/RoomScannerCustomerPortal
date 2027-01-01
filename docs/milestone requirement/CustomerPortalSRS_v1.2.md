# RoomScanner — Customer Portal (CP) SRS

> **Auto-converted from `CustomerPortalSRS_v1.2.pdf`** for AI/text access (14 pages). The PDF remains the source of truth; tables/layout are flattened to text here.
>
> **Changes since v1.0** (the old version is in `docs/archive/old-srs/CustomerPortalSRS_v1.0.md`):
> - **Bonus for Milestone 1** (extra marks when designed, no deduction when missing): escrow payment (CP-MONEY-U04), the 2-month favourited-event notification (CP-EVENT-U03), and full-text search (CP-SEARCH-M01). Team 12 designs CP-EVENT-U03 and CP-SEARCH-M01; escrow stays out of scope.
> - No other requirement text changed.

---

RoomScanner - Customer Portal
Software Requirements Specification
This document defines the functional requirements and integration obligations of the Customer Portal Development Team. Use it to plan the project and prepare evidence for assessment.
Contents
1. Purpose and Scope ................................................................................................................... 2 2. Functional Features ................................................................................................................. 3
2.1. Customer registration .......................................................................................................... 3 2.1.1. Simplex ........................................................................................................................ 3 2.1.2. Medium ........................................................................................................................ 3 2.1.3. Ultimo .......................................................................................................................... 4
2.2. Customer login and session handling.................................................................................. 4 2.2.1. Simplex ........................................................................................................................ 4 2.2.2. Medium ........................................................................................................................ 5 2.2.3. Ultimo .......................................................................................................................... 5
2.3. Customer profile management ............................................................................................ 6 2.3.1. Simplex ........................................................................................................................ 6 2.3.2. Medium ........................................................................................................................ 6 2.3.3. Ultimo .......................................................................................................................... 6
2.4. Room search and room details ............................................................................................ 6 2.4.1. Simplex ........................................................................................................................ 7 2.4.2. Medium ........................................................................................................................ 7
2.5. Premium membership and regional event benefits ............................................................. 7 2.5.1. Simplex ........................................................................................................................ 8 2.5.2. Medium ........................................................................................................................ 8 2.5.3. Ultimo .......................................................................................................................... 9
2.6. Customer reviews and rating statistics (Primary Resource)................................................ 9 2.6.1. Simplex ........................................................................................................................ 9 2.6.2. Medium ...................................................................................................................... 10 2.6.3. Ultimo ........................................................................................................................ 10
2.7. Booking requests, payment and customer outcomes ........................................................ 11 2.7.1. Simplex ...................................................................................................................... 11 2.7.2. Medium ...................................................................................................................... 12 2.7.3. Ultimo ........................................................................................................................ 12
3. Subsystem Exchange Responsibilities .................................................................................. 13
Page 1


Amendments for Milestone 1
The following features are marked as bonus in Milestone 1. System Designs include the following features will receive extra mark on the final grade. Failure to address the below features result in no grade deduction: 1/ Escrow Payment (CP-MONEY-U04). 2/ Notification of Favorited Event within a two-month period (CP-EVENT-U03) 3/ Full Text Search (CP-SEARCH-M01)
1. Purpose and Scope
RoomScanner is an accommodation booking system comprising the Customer Portal and Provider Portal. Customers use the Customer Portal to find and book rooms offered by accommodation providers and rate their booking experience. The two teams work together as one squad to deliver a complete system, from publishing available rooms to confirming bookings and presenting customer feedback. Each squad is assigned a sub-region (e.g., South East Asia, West Europe), and must select two countries to provide the room booking services.
Page 2


The Customer Portal helps customers find accommodation providers at their intended tourist destination, browse available rooms, read provider ratings and reviews, and make bookings. An admin interface supports the creation of regional tourist events, which Premium customers can explore and favorite for future visits. Event notifications link customers to accommodation searches in the event’s location, helping them plan and book their stay.As an advanced requirement, the RoomScanner squad collaborates with another squad serving a different subregion. Through a shared PMS, every room published for cross-platform sharing becomes visible and bookable on both platforms, with associated customer ratings and reviews available across the partnered platforms. Accommodation providers enable this access through their annual PMS subscription.

2. Functional Features

2.1. Customer registration
Register customer accounts. Profile media is separate from registration. The permitted local form fields are email, phone number, country of residence, optional passport number, birthday, password and repeat password. The same permitted form fields apply to the provider-account registration.

2.1.1. Simplex

ID CP-REG-S01 CP-REG-S02 CP-REG-S03 CP-REG-S04

Requirement
Allow customers to register using only email, phone number, country of residence, birthday, password, repeat password, and an optional passport number. Email, phone number, password, birthday and country are required;
Reject duplicate registered email addresses within this subsystem.
Send an activation email with activation instructions. Permit password login only after account activation.
Provide country of residence as a selectable list. Do not equate it with the phone's country code or the accommodation's country.

Required evidence: A valid local account is created; duplicate email is rejected; country is selected; login is denied before activation and permitted after activation.

2.1.2. Medium

ID CP-REG-M01
CP-REG-M02

Requirement
Validate local passwords: at least eight characters, including one number, one special character and one uppercase letter.
Validate email: match local-part@domain pattern, fewer than 255 characters, exactly one @, domain has at least one dot. Both domain and local-part permit only alphanumeric characters, hyphen, and underscore. Other special characters are not valid

Page 3


ID CP-REG-M03 CP-REG-M04

Requirement
Validate phone numbers using a valid international dialing code followed by digits, with fewer than 13 digits after that code; use the same representation for phone login.
Enforce these validations on both frontend and backend and show clear errors. Birthday validation and age constraints are not required.

Required evidence: Invalid values are rejected with clear feedback in the UI and by direct backend requests that bypass frontend validation.

2.1.3. Ultimo

ID CP-REG-U01 CP-REG-U02
CP-REG-U03

Requirement
Support registration using one selected SSO provider: Google, Microsoft, or Facebook. Use that same provider for SSO login.
Persist an SSO account profile by prompting missing registration fields. SSO accounts must not gain local-password access. Email validation is not required for SSO registration.
Choose and justify an account shard key and save new accounts in the correct shard. Design account placement and routing consistently with Login to enable authentication of registered customers.

Required evidence SSO prompts for missing registration information and creates a persistent account without local-password access or local email validation. Accounts are stored in the intended shards, and the chosen key supports subsequent login.

2.2. Customer login and session handling
Local accounts may log in using email or phone plus password. JWE replaces JWS at Medium. Successful Ultimo SSO authentication must also return an application-issued JWE containing provider-derived identity and the application user ID and role to the frontend. Redis revocation and access/refresh behavior apply to all accounts.

2.2.1. Simplex

ID

Requirement

Authenticate an activated local account using either its registered email or CP-LOGIN-S01 registered phone number and password, including international calling-
code information for phone login.

CP-LOGIN-S02

Issue a JWS carrying signed identity information, such as the application user ID and role, after successful local authentication.

Required evidence: The same account authenticates with either identifier, and the issued JWS contains the intended signed identity.

Page 4


2.2.2. Medium
For local authentication, JWE replaces the Simplex JWS token.

ID

Requirement

CP-LOGIN-M01

Issue a JWE containing encrypted user identity information instead of a JWS after successful local login.

Block an account after five failed login attempts within 60 seconds. CP-LOGIN-M02 Combine attempts through its email and phone into the same account-level
count; document the lockout duration and recovery policy.

CP-LOGIN-M03

Revoke/invalidate the JWE on logout or expiry. Reject authenticated access with revoked or expired tokens.

CP-LOGIN-M04

Use a dedicated Redis instance to store and check non-SSO JWE revocation status during token validation.

Required evidence: Local login returns JWE; mixed email/phone failures reach the same limit; logout and expiry prevent token reuse through Redis-backed checks.

2.2.3. Ultimo

ID

Requirement

CP-LOGIN-U01

Authenticate through the SSO provider selected for Registration. After successful SSO authentication, the backend must issue an application JWE containing identity information obtained from that provider, together with the application user ID and role, and return the JWE to the frontend.

CP-LOGIN-U02

For both local and SSO application sessions, use short-lived application Access Tokens and longer-lived Refresh Tokens to refresh authentication without repeated credential entry. Access Tokens carrying user identity must use JWE.

Route both email and phone login to the account's correct shard before CP-LOGIN-U03 querying the account. Do not broadcast or sequentially probe unrelated
account shards to discover the user.

For email login, use Redis to map email to shard ID, optionally user ID; CP-LOGIN-U04 query the selected shard and then verify credentials. The routing mapping
is not authentication.

CP-LOGIN-U06

Apply a circuit breaker: fast-fail calls to an unavailable Login destination while its circuit is open, probe recovery and resume requests to healthy/recovered destinations. If none is healthy, return controlled temporary unavailability. Invalid credentials shall be distinguished from service unavailability; never grant access without authentication.

Required evidence: SSO returns an application JWE to the frontend; demonstrate that its decrypted payload contains provider-derived identity information together with the application user ID and role. Application session refresh works for local and SSO accounts; both local-login

Page 5


identifiers reach the correct shard without scans, including routing-cache misses. Unavailable destinations fast-fail with controlled unavailability; recovery restores calls.

2.3. Customer profile management
Allow customers to manage their own permitted account/contact information. Do not require a public showcase profile, gallery or video feature for customer accounts.

2.3.1. Simplex

ID

Requirement

CP-PROFILES01

Allow authenticated customers to view and edit permitted account/contact information, including country of residence, save changes and display the saved values. Respect existing validation, identity rules and the restriction against local-password access for SSO accounts.

Required evidence: Permitted customer edits are updated correctly and remain subject to local/SSO identity rules.

2.3.2. Medium

ID

Requirement

CP-PROFILE- Allow customers to upload/display an avatar and automatically resize and

M01

compress the image to a team-defined standard display size.

Required evidence: An uploaded avatar is automatically resized, compressed and displayed.

2.3.3. Ultimo

ID

Requirement

CP-PROFILE- Immediately persist accepted profile changes in the appropriate shard and

U01

return the saved account on subsequent retrieval.

CP-PROFILEU02

If an allowed edit changes the actual shard key and destination shard, migrate the complete account record. Profile retrieval and email/phone login must still locate it correctly; otherwise update its existing shard.

Required evidence: Edits persist in the correct shard; an allowed placement-changing edit migrates the account and preserves working profile access and login.
2.4. Room search and room details
The room catalogue and its authoritative availability belong to Provider Portal. Customer Portal supplies the customer-facing search UI and requests matching rooms or the rooms of a selected provider. Teams agree searchable fields, date/availability semantics, filters and result contents; private customer/provider data must not be public search data.

Page 6


2.4.1. Simplex

ID

Requirement

CP-SEARCHS01

Enable customers to perform case-insensitive substring search on providers offering available rooms at a selected city by types of room or accommodation provider. The room types are Bunk Bed, Single/Twin Bed, and Double Bed.
For example, searching for Single/Twin Bed in Saigon with search team “he” can return “Sheraton Hotel”, “Henry Suites”.

Send the customer's search term to Provider Portal and display the returned matching providers.

CP-SEARCHS02

Offer keyword searching as stated in CP-SEARCH-01 and single/multiple selections for filters on services. Provide at least 4 services, e.g., Free WiFi, Private Bathroom, Air-conditioning, Facilities for Disabled Guests,

CP-SEARCHS03

Clicking on a provider shows the available room listings. Display each matching room summary and allow the customer to open its details, using the provider/room information returned by Provider Portal.

Required evidence: Selected criteria reach the partner service; matching summaries open the corresponding room details. A standalone partner mock is permitted at Simplex integration.

2.4.2. Medium

ID

Requirement

CP-SEARCHM01
(bonus)

Use the partner's multi-field Full-Text Search capability through the agreed API, and combine it with room and service filters using an OR semantics. For example, searching “Single Bed Free WiFi Homestay” returns all Homestay providers offering Single Bed and Free WiFi.

CP-SEARCH- Lazy load matching accommodation providers; the interaction and

M02

retrieval technique are chosen by the team.

CP-SEARCH- Provide a responsive desktop/mobile search interface and show relevant

M03

room/provider classifications with results.

Required evidence: FTS/filter requests return appropriate matches; results lazy load and display correctly on desktop and mobile. Provider Portal performs authoritative retrieval.
2.5. Premium membership and regional event benefits
Customer membership is Standard or Premium. Premium costs USD 100 per year and provides access to regional tourist events (e.g., Hùng King’s Temple Festival in Viet Tri City, Phu Tho Province, Vietnam; Lantern Festival in New Taipei City, Taiwan). Event administration belongs to Customer Portal. After favorite a regional event, premium customers receive suggestions of available room in the City of the event.

Page 7


2.5.1. Simplex

ID

Requirement

CP-SUB-S01

Integrate a third-party payment sandbox for purchasing the $100 annual Premium membership. Activate Premium only after successful payment and display the customer's resulting status.

CP-SUB-S02

Persist the active subscription period and end Premium entitlement at annual expiry unless a new subscription is purchased. Display the resulting status. Renewal and automatic-renewal features are not required.

Allow admin staff to create and manage special regional events, including information and location of the event. CP-EVENT-S01

Display the content of regional events only to Premium Customers.

Required evidence: A sandbox purchase updates the visible membership; failed payment grants no benefit. Expiry updates status/access and sends configured emails. An admin manages regional events.

2.5.2. Medium

ID CP-EVENT-
M01
CP-EVENTM02
CP-EVENTM03

Requirement
Allow only active Premium customers to favorite individual regional events and persist those selected targets. Favorites are events, not cities or places;
Provide the favorite event and city information to Provider Portal, which publishes the response containing suggestions of two most highly rated accommodation providers in that City. For each provider, shows the price per night, logo URL, type, name, overall rating, and accommodation provider’s name.
Display a real-time in-app notification in the Customer Portal Frontend with brief event information, its location, data of the top two Accommodation Providers, and a link opening Customer Portal's search UI for all accommodation providers available in the event's city.

Required evidence: An eligible Premium customer saves and retrieves individual-event favorites as real-time notification in the frontend. Standard/expired membership does not receive Premium-only benefits.

Page 8


2.5.3. Ultimo

ID

Requirement

CP-EVENT-U01

Upon the favorite of a regional-event, send a Kafka messaging topic and provide the agreed event and city information to Provider Portal, which returns a Kafka notification message containing suggestions of available rooms at the event location with data stated in CP-EVENT-M02.

Use a dedicated Kafka consumer to receive Provider Portal's event CP-EVENT-U02 messages and display notifications in the Customer Portal frontend only to
eligible active Premium customers who favored that event.

Coordinate with Provider Portal so a favorite is notified in real-time in the frontend when the event is ongoing or begins within two months;

CP-EVENT-U03 (bonus)

For example, Hùng King’s Temple Festival begins on 12 April 2027 (6 March 2027 in Lunar Calendar). Tim favorites the event on 15 February 2027; Andy favorites the event on 12 December 2026. Tim will be notified immediately as he favorites the event after 11 February 2027 (two months before the event starts), while Andy receives the notification on 11 February 2027, as he favorited the event before the two-month milestone.

Required evidence: Customer Portal creates the topics; Provider Portal publishes and Customer Portal consumes/displays. Demonstrate eligible recipients, both immediate cases, the two-month trigger and the correct city-search link; an arbitrary event edit does not override timing.

2.6. Customer reviews and rating statistics (Primary Resource)
Customer reviews and rating statistics are resources owned by Customer Portal. Due to the short duration of the project, a review applies to an accommodation provider instead of a room, and an eligible customer may start reviewing on the first day of that booked stay. Reviews remain editable. Provider Portal owns booking eligibility evidence. Teams are not required to create real-time rating updates when a customer creates or edits a rating.

2.6.1. Simplex

ID
CP-RATINGS01
CP-RATINGS02
CP-RATINGS03

Requirement
Allow a customer to create a review for a room from the first day of the relevant booked stay, using booking information from Provider Portal to establish eligibility.
Allow customers to list/view their reviews and edit their own review. Capture an independently entered Overall score from 1 to 5; it is not calculated from subcategory scores and has no preset feedback options.
Allow optional written feedback of up to 1,000 words.

Page 9


ID
CP-RATINGS04

Requirement
Allow the customer to delete an owned review by preserving and moving it to a separate archive table or shard. Exclude deleted reviews from the active dataset and ordinary active lists/queries, while retaining identity and necessary references.

Required evidence: An eligible review can be created, read and edited; pre-stay creation is rejected; Overall is independent; the text limit is enforced. Deletion preserves the archive record and removes it from active queries.

2.6.2. Medium

ID
CP-RATINGM01

Requirement
Capture 1–5 star scores for Service, Friendliness and Room. For each subcategory.
Provide two preset feedback options for each rating group: 1–2, 3 and 4–5 stars. Preset feedback is not applied to Overall rating.

CP-RATINGM02
CP-RATINGM03

For each chosen rating group, customers can choose from zero to two applicable feedback options. For example, if a customer rates Service with 4 stars, show two feedback options: “The food is delicious”, “The services are highly convenient and efficient”. The goal is to help customers express their thoughts without typing. The free-text typing is for addressing other concerns or personal feelings.
Provide review data and calculate the requested Overall and subcategory statistics. Including the counts of all ratings and percentages for each preset feedback option, e.g., 60% of customers chose “The food is delicious” feedback.

Required evidence: All three subcategories have the correct star-group feedback options; customers can submit a rating with zero to all of the feedback options alongside rating stars and the 1000-word comment.

2.6.3. Ultimo

ID
CP-RATINGU01
CP-RATINGU02

Requirement
On Provider Portal's Kafka request, return the requested statistics on the response channel correlated to the request. Support this integration whether Customer Portal is a modular monolith or microservices; no realtime rating-change push or display refresh is required.
Use shard-key information to retrieve from only the shard or set of shards relevant to the rating information retrieval from PP. Avoid querying unrelated-shard to collect the required rating information.

Page 10


Required evidence: Provider Portal issues an on-demand Kafka request and receives the matching calculated statistics. Edits affect subsequent requested results under the documented aggregation rules; there is no required automatic rating publication.

2.7. Booking requests, payment and customer outcomes
Customer Portal is the payer/customer team; Provider Portal is the beneficiary/resource team and owns reservations/bookings. Customer Portal supplies the customer, relevant membership, selected room, dates and requested quantity as agreed in the contract. A listing is a room with a quantity. Only the receptionist, using the provider's single account, approves a booking; customer or receptionist cancellation is permitted.

2.7.1. Simplex

ID

Requirement

CP-BOOK-S01

Submit booking creation data through Provider Portal's provided service. Supply relevant customer and membership details in the request.

CP-BOOK-S02

Collect requested room quantity and adult/child tourist counts and enforce room quantity <= adults + children. Requested rooms are marked reserved in Provider Portal while awaiting receptionist approval, with no automatic pending expiry.

CP-BOOK-S02

Display Bookings as three separate groups in the UI: 1/ Pending and Active, i.e., bookings with complete payment status and are before the final booking date. 2/ Not Reviewed 3/ Past, i.e., reviewed and the current date is after the final booking date.

CP-MONEYS01

Issue the transaction order and simulate payment without a third-party provider. Provider Portal issues completion or cancellation; reflect booking outcomes to the customer. Notify the customer via email when the booking is successfully confirmed.

CP-MONEYM02

Leave business approval/completion or cancellation/refund to Provider Portal. Do not capture again on receptionist approval or let Customer Portal independently complete the full lifecycle.

Required evidence: The partner stores the request, reserves the correct quantity and permits only receptionist approval. The payer issues a simulated transaction and receives the beneficiary's completion/cancellation. The customer sees confirmation.

Page 11


2.7.2. Medium

ID

Requirement

CP-MONEYM01

Initiate the reservation payment through a sandbox environment of a thirdparty payment gateway (e.g., Stripe or Paypal). Failed transaction must be reported to the user with the exact error cause. A booking order is sent only after a successful payment.

Tracking the balance of customer or accommodation provider is not required in this setting.

CP- MONEY - When PP system cancel the booking, CP is informed when the cancellation

M02

is successful and display a real-time notification to the customer.

CP-MONEYM03

Allow customer cancellation requests and coordinate them with Provider Portal, which requires the beneficiary-side to issue a cancel the reservation and trigger a refund as required in CP-Money-M02. Internal customer/provider balance tracking is not required when paying via a third-party payment gateway.

Required evidence: A sandbox capture precedes beneficiary review. Approval causes no second capture; cancellation returns the actual refund outcome. The customer sees correct statuses, the selected discount is honored, and neither team alone controls the entire process.

2.7.3. Ultimo

CP-MONEY- Submit booking creation data and receive responses through Provider

U01

Portal's provided service via Kafka.

CP-MONEYU02

Receive the beneficiary's actual completion, or cancellation with refund from the PP system, and display it to the customer for that order. Clearly distinguish pending or cancelled order from final completion to the customers.

CP- MONEY U03

Allow customer cancellation requests and coordinate them with Provider Portal, which executes the beneficiary-side cancellation/refund decision. Internal customer/provider balance tracking is not required when paying via a third-party payment gateway.

CP-MONEYU04
(bonus)

Implement an escrow payment mechanism to reserve the room. Escrow’s mechanism means a third party holds the customer’s money until the agreed conditions for releasing it are satisfied. There are five operations in this payment method:
1/ Authorize: Reserve an amount on the customer’s payment method. The payment has not yet been captured. 2/ Capture: Collect the authorized payment from the customer. 3/ Release or transfer: Move captured funds to the accommodation provider where the selected payment integration supports this. 4/ Payout: Move funds from a payment-provider account to a bank

Page 12


account. 5/ Refund: Return a previously captured payment to the customer.
Initiate the reservation through a third-party sandbox, obtain required customer authorization and successfully capture payment before the transaction is available for beneficiary review. Failed/incomplete capture must not appear as paid and ready for review.
3. Subsystem Exchange Responsibilities
Use the following responsibility map to agree the API contract with the partner. Feature-specific rules and the selected integration transport apply to each exchange.
Room search, catalogue and availability Provides Search criteria, selected provider/room ID and relevant query context. Consumes matched available listings, quantities, room images, amenities, provider details and availability; PP performs FTS/shard retrieval. Partner reference Provider Portal
Booking creation, eligibility and outcomes Provides Customer/membership details and selected-room booking request, including quantity and tourist counts. Consumes PP-owned reservation/booking references, eligibility information, confirmation/cancellation and inventory outcomes. Partner reference Provider Portal
Monetary order and status Provides Payer order/initiation; at Medium successful sandbox capture before beneficiary review and customer cancellation request. Consumes Beneficiary approval/completion or cancellation/refund outcome; display the actual result to the customer. Partner reference Provider Portal
Reviews and rating statistics Provides Review/rating data and CP-calculated statistics via on-demand Kafka response correlated to PP request; no rating-change push. Ultimo rating requests continue through a redundant service when the primary fails. Consumes Authorized statistics scope/request and booking eligibility information. Partner reference Provider Portal
Regional-event notifications Provides Admin-managed events, event topics, agreed event/city/target information and frontend room-search route.
Page 13


Consumes PP-published Kafka event messages; deliver/display only to eligible Premium event favorites at the confirmed times. Partner reference Provider Portal Premium room discounts Provides Relevant customer membership and order information within agreed access scope. Consumes The discount package assigned to the selected room and agreed application rules. Partner reference Provider Portal Cross-ecosystem PMS Provides Only squad-agreed customer/order fields required by authorized PMS operations. Consumes Only squad-agreed cross-platform operations/data; Partner reference Provider Portal, partnered Squad(s), and shared PMS
Page 14
