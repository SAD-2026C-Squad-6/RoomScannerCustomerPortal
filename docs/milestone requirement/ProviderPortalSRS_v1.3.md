# RoomScanner — Provider Portal (PP) SRS

> **Auto-converted from `ProviderPortalSRS_v1.3.pdf`** for AI/text access (16 pages). The PDF remains the source of truth; tables/layout are flattened to text here.
>
> **Changes since v1.0** (the old version is in `docs/archive/old-srs/ProviderPortalSRS_v1.0.md`):
> - PP-SEARCH-S02/S03 split: for **CP's** room search, PP returns quantity, provider icon, services and offered room types. Rating and comments are required only for searches by Accommodation Providers.
> - Marked as bonus for PP: publishing the regional-event notification on the topic CP creates (PP-EVENT-U01/U02), the escrow release step, and the full-text search example.
> - No other requirement text changed.

---

RoomScanner - Provider Portal
Software Requirements Specification
This document defines the functional requirements and integration obligations of the Provider Portal Development Team. Use it to plan the project and prepare evidence for assessment.
Contents
1. Purpose and Scope ................................................................................................................... 2 2. Functional Features ................................................................................................................. 3
2.1 Provider account registration ............................................................................................... 3 2.1.1. Simplex ........................................................................................................................ 3 2.1.2. Medium ........................................................................................................................ 3 2.1.3. Ultimo .......................................................................................................................... 4
2.2 Provider login and session handling .................................................................................... 4 2.2.1. Simplex ........................................................................................................................ 4 2.2.2. Medium ........................................................................................................................ 4 2.2.3. Ultimo .......................................................................................................................... 5
2.3 Provider profile management ............................................................................................... 5 2.3.1. Simplex ........................................................................................................................ 6 2.3.2. Medium ........................................................................................................................ 6 2.3.3. Ultimo .......................................................................................................................... 6
2.4 Room resources, images and classification.......................................................................... 6 2.4.1. Simplex ........................................................................................................................ 6 2.4.2. Medium ........................................................................................................................ 7 2.4.3. Ultimo .......................................................................................................................... 7
2.5 Room search services for Accommodation Provider and Customer Portal ......................... 7 2.5.1. Simplex ........................................................................................................................ 8 2.5.2. Medium ........................................................................................................................ 8 2.5.3. Ultimo .......................................................................................................................... 8
2.6 Reservations (Primary Resource), booking approval and monetary outcomes ................... 9 2.6.1. Simplex ........................................................................................................................ 9 2.6.2. Medium ...................................................................................................................... 10 2.6.3. Ultimo ........................................................................................................................ 10
2.7 Accommodation provider reviews and requested rating statistics ..................................... 11 2.7.1. Simplex ...................................................................................................................... 11 2.7.2. Medium ...................................................................................................................... 12 2.7.3. Ultimo ........................................................................................................................ 12
2.8 Premium discount packages and room policy selection .................................................... 12 2.8.1. Simplex ...................................................................................................................... 13 2.8.2. Medium ...................................................................................................................... 13 2.8.3. Ultimo ........................................................................................................................ 13
2.9 Provider paid PMS subscription and cross platform access............................................... 13 2.9.1. Simplex ...................................................................................................................... 13 2.9.2. Medium ...................................................................................................................... 13 2.9.3. Ultimo ........................................................................................................................ 14
2.10 Regional event message publication ................................................................................ 14 2.10.1. Simplex .................................................................................................................... 14 2.10.2. Medium .................................................................................................................... 14 2.10.3. Ultimo ...................................................................................................................... 14
3. Subsystem Exchange Responsibilities .................................................................................. 15
Page 1


Amendment in Version 1.3
1/ Modify PP-Search-S02 to include specific data returned to the Customer Provider and/or Accommodation Provider.
1. Purpose and Scope
RoomScanner is an accommodation booking system comprising the Customer Portal and Provider Portal. Customers use the Customer Portal to find and book rooms offered by accommodation providers and rate their booking experience. The two teams work together as one squad to deliver a complete system, from publishing available rooms to confirming bookings and presenting customer feedback. Each squad is assigned a sub-region (e.g., South East Asia, West Europe), and must select two countries to provide the room booking services. The Provider Portal enables accommodation providers to manage their accounts, branches, rooms and services; confirm or cancel bookings; monitor branch reservations; view customer feedback; and manage discounts and their annual Property Management System (PMS) subscription. As an advanced requirement, the RoomScanner squad collaborates with another squad serving a different subregion. Through a shared PMS, every room published for cross-platform sharing becomes visible and bookable on both platforms, with associated customer ratings and reviews available across the partnered platforms. Accommodation providers enable this access through their annual PMS subscription.
Page 2


2. Functional Features

2.1 Provider account registration
Register one account per accommodation provider. The receptionist uses that account; separate staff accounts are not required. Provider/property details belong to the provider profile, outside the registration form.
2.1.1. Simplex

ID PP-REG-S01 PP-REG-S02 PP-REG-S03 PP-REG-S04

Requirement
Allow providers to register using only email, phone number, country, company name, address, password, and repeat password. All fields are required.
Reject duplicate registered email addresses within this subsystem.
Send an activation email with activation instructions. Permit password login only after account activation.
Provide country of residence as a selectable list. Do not equate it with the phone's country code or the accommodation's country.

Required evidence: A valid account with all mandatory fields is created; duplicate email is rejected; country is selected; password login is denied before activation and permitted after activation.

2.1.2. Medium

ID PP-REG-M01 PP-REG-M02
PP-REG-M03

Requirement
Validate local passwords: at least eight characters, including one number, one special character and one uppercase letter.
Validate email using the local-part@domain pattern: fewer than 255 characters and exactly one @. The local part permits only alphanumeric characters, hyphens and underscores. Domain labels permit the same characters and are separated by dots; the domain must contain at least one dot. Reject other special characters.
Validate phone numbers using a valid international dialing code followed by digits, with fewer than 13 digits after that code; use the same representation for phone login.

Required evidence: Invalid values are rejected with clear feedback in the UI and by direct backend requests that bypass frontend validation.

Page 3


2.1.3. Ultimo

ID PP-REG-U01 PP-REG-U02
PP-REG-U03

Requirement
Support registration using one selected SSO provider: Google, Microsoft, or Facebook. Use that same provider for SSO login.
Persist an SSO account profile by prompting for missing required nonpassword fields from the permitted registration set. SSO accounts must not gain local-password access. Email validation is not required for SSO registration.
Choose and justify an account shard key and save new accounts in the correct shard. Design account placement and routing consistently with Login to enable authentication of registered providers.

Required evidence: SSO prompts for missing registration information and creates a persistent account without local-password access or local email validation. Accounts are stored in the intended shards, and the chosen key supports subsequent login.

2.2 Provider login and session handling
Local accounts may log in using email or phone plus password. JWE replaces JWS at Medium. Successful Ultimo SSO authentication must also return an application-issued JWE containing provider-derived identity and the application user ID and role to the frontend. Redis revocation and application access/refresh behavior apply to both local and SSO accounts at their applicable feature levels.

2.2.1. Simplex

ID

Requirement

Authenticate an activated local account using either its registered email or PP-LOGIN-S01 registered phone number and password, including international calling-
code information for phone login.

Return a signed JWS carrying user identity information, including the PP-LOGIN-S02 application user ID and role, to the frontend after successful local
authentication.

Required evidence: The same account authenticates with either identifier, and the issued JWS contains the intended signed identity.

2.2.2. Medium
For local authentication, JWE replaces the Simplex JWS token.

ID

Requirement

PP-LOGIN-M01

Issue a JWE containing encrypted user identity information instead of a JWS after successful local login.

Page 4


ID

Requirement

Block an account after five failed login attempts within 60 seconds. PP-LOGIN-M02 Combine attempts through its email and phone into the same account-level
count; document the lockout duration and recovery policy.

PP-LOGIN-M03

Revoke/invalidate the JWE on logout or expiry. Reject authenticated access with revoked or expired tokens.

PP-LOGIN-M04

Use a dedicated Redis instance to store and check non-SSO JWE revocation status during token validation.

Required evidence: Local login returns JWE; mixed email/phone failures reach the same limit; logout and expiry prevent token reuse through Redis-backed checks.

2.2.3. Ultimo

ID

Requirement

PP-LOGIN-U01

Authenticate through the SSO provider selected for Registration. After successful SSO authentication, the backend must issue an application JWE containing identity information obtained from that provider, together with the application user ID and role, and return the JWE to the frontend.

PP-LOGIN-U02

For both local and SSO application sessions, use short-lived application Access Tokens and longer-lived Refresh Tokens to refresh authentication without repeated credential entry. Access Tokens carrying user identity must use JWE.

Route both email and phone login to the account's correct shard before PP-LOGIN-U03 querying the account. Do not broadcast or sequentially probe unrelated
account shards to discover the user.

For email login, use Redis to map email to shard ID, optionally user ID; PP-LOGIN-U04 query the selected shard and then verify credentials. The routing mapping
is not authentication.

PP-LOGIN-U06

Apply a circuit breaker: fast-fail calls to an unavailable Login destination while its circuit is open, probe recovery and resume requests to healthy/recovered destinations. If none is healthy, return controlled temporary unavailability. Invalid credentials shall be distinguished from service unavailability; never grant access without authentication.

Required evidence: SSO returns an application JWE to the frontend; demonstrate that its decrypted payload contains provider-derived identity information together with the application user ID and role. Application session refresh works for local and SSO accounts; both local-login identifiers reach the correct shard without scans, including routing-cache misses. Unavailable destinations fast-fail with controlled unavailability; recovery restores calls.
2.3 Provider profile management
Manage the account's public accommodation-provider profile. Support Resort, Hotel, Motel/Hostel and Homestay as the four provider categories.

Page 5


2.3.1. Simplex

ID
PP-PROFILES01

Requirement
Allow authenticated providers to view and edit permitted account/contact information, including country of residence, save changes and display the saved values. Respect existing validation, identity rules and the restriction against local-password access for SSO accounts when applicable.

Required evidence: Permitted edits, including country of operation, are updated correctly; remain subject to local/SSO identity rules.

2.3.2. Medium

ID
PP-PROFILEM01

Requirement
Allow upload and display of a provider profile/logo image and automatically resize and compress it to a team-defined standard display size.

Required evidence: An uploaded avatar is automatically resized, compressed and displayed.

2.3.3. Ultimo

ID
PP-PROFILEU01
PP-PROFILEU02

Requirement
Immediately persist accepted profile changes in the appropriate shard and return the saved account on subsequent retrieval.
If an allowed edit changes the actual shard key and destination shard, migrate the complete account record. Profile retrieval and email/phone login must still locate it correctly; otherwise update its existing shard.

Required evidence: Edits persist in the correct shard; an allowed placement-changing edit migrates the account and preserves working profile access and login.

2.4 Room resources, images and classification
Providers manage their owned room listings and available quantities. Provider Portal is the authoritative room data owner. Teams define room/profile fields, date/capacity rules, image limits and booking-related edit/delete restrictions. Preserve active reservations/bookings and necessary references.

2.4.1. Simplex

ID

Requirement

Allow an authenticated provider to create multiple branches, each branch PP-ROOM-S01 represents a property at a particular address. The city and country of the
branch must be in the squad's assigned subregion.

Page 6


ID

Requirement

PP-ROOM-S02

Allow an authenticated provider to create room listings for a branch. Each listing represents a room with a quantity.

PP-ROOM-S03

Allow the provider to list/view its room details and update permitted room and availability information.

PP-ROOM-S04

Allow authorized deletion subject to booking-related restrictions by moving the preserved room record to a separate archive table. Retain identity and references; remove it from active storage and exclude archive storage from ordinary active-room lists/searches/queries.

PP-ROOM-S05

Allow multiple images for each room and return them with the room details where appropriate.

Represent the four room amenities: Free Wifi, Kitchen, Washing Machine PP-ROOM-S06 and Pets Allowed. Retain the provider's category: Resort, Hotel,
Motel/Hostel or Home Stay.

Required evidence: A provider creates, reads and edits its listings, images and amenities. Deleted records move to archive storage, leave active queries and preserve references; unauthorized changes are rejected.

2.4.2. Medium

ID

Requirement

Allow the provider to add/remove the applicable amenity/classification PP-ROOM-M01 assignments for its rooms, using the domain's fixed classifications rather
than inventing a required free-form tag taxonomy.

PP-ROOM-M02

Retrieve/display related booking records in the defined workflow lists, show newly received pending records first, and allow selected records to be archived from the active workflow while preserving authoritative data and references. Archiving is distinct from booking cancellation or room deletion.

Required evidence: Room classifications can be edited. Related bookings appear in the proper categories with newest pending first, and workflow archiving preserves the record.
2.4.3. Ultimo
There is no Ultimo requirements for this feature.
2.5 Room search services for Accommodation Provider and Customer Portal
Provider Portal implements authoritative search over its owned rooms. Customer Portal supplies the customer UI and consumes the results.

Page 7


2.5.1. Simplex

ID
PP-SEARCHS01

Requirement
Provide CP the list of Accommodation Provider whose name is included in the search term and rooms matched a selected city and room category (Resort, Hotel, Hostel/Motel, and Homestay).
Support case-insensitive keywords in the search term and services filter on at least 4 values, e.g., Free WiFi, Private Bathroom, Air-conditioning, Facilities for Disabled Guests.
Return the matched room and Accommodation Providers with summaries and detailed data needed by CP and/or Accommodation Providers.

PP-SEARCHS02

For Room search requests made by Accommodation Providers, including applicable quantity, provider icon, services, rating, comments, and offered room types. Do not disclose unrelated private account data.

PP-SEARCHS03

For Room search requests made by CP, including applicable quantity, provider icon, services, and offered room types. Do not disclose unrelated private account data.
Return available room listings for a selected provider. Display the room name, available quantity, price per night, and images.

Required evidence: Return the expected matching provider or room listings. Keyword/filter behavior follows the contract and private data are excluded.

2.5.2. Medium

ID
PP-SEARCHM01
(bonus)
PP-SEARCHM02

Requirement
Implement multi-field Full-Text Search capability through the agreed API and combine it with room and service filters using an OR semantics. For example, a request from CP searching “Single Bed Free WiFi Homestay” returns all Homestay providers offering Single Bed and Free WiFi.
Lazy load matching accommodation providers; the interaction and retrieval technique are chosen by the team.

Required evidence: FTS and combined filters return expected matches; the partner can lazy load results and display classifications.

2.5.3. Ultimo

ID
PP-SEARCHU01

Requirement
Use shard-key information to retrieve from only the shard or set of shards relevant to the search criteria. Avoid querying unrelated-shard to collect the required rating information.

Page 8


ID
PP-SEARCHU02

Requirement
On CP's Kafka request, return the requested provider/listings on another Kafka response channel correlated to the request. Support this integration whether CP backend is a modular monolith or microservices

Required evidence: An end-to-end room search produces the correct matches from relevant shards. No Search-specific benchmark or scalability/design-presentation requirement is added.

2.6 Reservations (Primary Resource), booking approval and monetary outcomes
Provider Portal owns reservation/booking persistence and is the beneficiary team. Customer Portal is the payer/customer team and supplies customer, membership and selected-room details. A customer or receptionist may cancel; only the receptionist, using the provider's account, approves. Medium uses direct payments and separate provider-to-customer return payouts. Escrow payment is an Ultimo replacement to the direct payment method in Medium.

2.6.1. Simplex

ID

Requirement

PP-BOOK-S01

Provide the booking-creation service/API used by Customer Portal and store the authoritative reservation. Accept the relevant customer and membership details supplied with the booking request and obtain any necessary order information from Customer Portal. Supply provider and booking period information needed to establish eligibility for accommodation-provider reviews.

Reserve the requested rooms while pending receptionist approval, with no PP-BOOK-S02 automatic expiry. Enforce requested room quantity <= adults + children;
coordinate provider’s booking cancellation with the CP.

PP-MONEYS01

Complete or cancel the simulated transaction order issued by CP, without a third-party payment provider. Provide receptionist-only booking approval and permitted customer/receptionist cancellation. Notify the CP when a room is booked or cancelled, and return the outcomes needed for CP’s customer confirmation email.

Required evidence: PP stores and reserves the request; only the receptionist approves it; cancellation is supported on both customer and receptionist. The beneficiary completes/cancels the payer's simulated order and both notification responsibilities are demonstrated.

Page 9


2.6.2. Medium

ID PP-MONEY-
M01
PP-MONEYM02
PP-MONEYM03

Requirement
Support direct customer-to-provider payment through a third-party payment sandbox. CP sends the booking order only after payment succeeds. Accept the successful payment reference, then reserve the booking for receptionist review. Approval confirms the booking without charging the customer again
When the receptionist or an authorized customer cancels a paid booking, cancel the reservation and have the provider issue a separate sandbox payout/transfer from its payment account to the customer. This outgoing payment returns the customer's money; it is separate from the original payment and is not the original payment's refund-API operation. Customer/provider balances and live-bank integration are not required.
Report actual booking confirmation/cancellation and return-payout status to Customer Portal for customer display and real-time cancellation notification. Distinguish a cancelled booking from a pending, failed or successful return payout. Report the payment provider's failure cause when available, and preserve the original payment and return-payout references after cancellation.

Required evidence: A successful direct customer-to-provider sandbox payment precedes the booking order. Receptionist approval makes no second charge. Cancelling a paid booking releases its reservation and produces a separate provider-to-customer payout with its own reference. Customer Portal receives the actual cancellation and payout outcomes, including pending or failed payouts.

2.6.3. Ultimo
Ultimo requires booking-service redundancy and Escrow payment. When selected, escrow replaces the Medium direct-payment and separate return-payout workflow for the affected bookings.

ID

Requirement

PP-BOOK-U01

Provide at least one redundant instance of the PP booking service. If the primary booking service fails, automatically forward booking requests from both the Provider Portal frontend and the Customer Portal subsystem to an available redundant instance through their normal entry points. The redundant instance must continue serving booking operations using the required booking data and compatible requests/responses.

On CP's Kafka request, return the requested provider/listings on the PP-ROOM-U02 response channel correlated to the request. Support this integration
whether CP backend is a modular monolith or microservices

Page 10


ID

Requirement

Implement an escrow-style sandbox payment flow with CP. Escrow’s mechanism means a third party holds the customer’s money until the agreed conditions for releasing it are satisfied. There are five operations in this payment method:

PP-MONEYU01
(bonus)

1/ Authorize: Reserve an amount on the customer’s payment method. The payment has not yet been captured. 2/ Capture: Collect the authorized payment from the customer. 3/ Release or transfer: Move captured funds to the accommodation provider where the selected payment integration supports this. 4/ Payout: Move funds from a payment-provider account to a bank account. 5/ Refund: Return a previously captured payment to the customer.

CP authorizes and captures payment before beneficiary review. Hold captured funds until receptionist approval, then release/transfer them to the provider without charging the customer again.

On cancellation, PP initiates the return of the held payment to the customer and reports the actual outcome. Escrow payment replaces Medium direct payments and separate return payouts for bookings using escrow.

Required evidence: Make the primary booking service unavailable and demonstrate successful requests from both the Provider Portal frontend and Customer Portal through the redundant instance. If escrow is implemented, demonstrate held funds, approval/release and cancellation/return outcomes. Booking-service redundancy is required at Ultimo;

2.7 Accommodation provider reviews and requested rating statistics
CP owns reviews of the accommodation provider as a whole and calculates provider-level statistics. Reviews do not target individual rooms; Room remains a rating subcategory where implemented. A customer may review from the first day of the relevant booked stay, using PP's booking eligibility information. Rating displays require no real-time updates. Teams define statistical measures and percentage denominators, allowing zero, one or both preset options to be selected.

2.7.1. Simplex

ID
PP-RATINGS01

Requirement
Retrieve and display CP’s Overall rating statistics and comments for the selected accommodation provider. Overall is entered independently on a 1to-5 scale and has no preset feedback options. Use partner-calculated statistics rather than recalculating authoritative results in PP.

Required evidence: The provider sees Overall statistics for the correct accommodationprovider account. Booking information identifies the provider and supports the customer's firstday eligibility; no individual-room review is required.

Page 11


2.7.2. Medium
At Medium, extend the accommodation-provider statistics to the subcategory ratings and their preset feedback options.

ID

Requirement

PP-RATINGM01

Retrieve and display provider-level Service, Friendliness and Room rating statistics and the count/percentage for each preset feedback option. Each subcategory uses a 1-to-5 scale with two options for each star group: 1–2, 3 and 4–5 stars. Customers may select zero, one or both applicable options. Overall has no preset options.

Use the CP's calculated results for the count of overall rating and percentage of each preset feedback. PP must not compute these statistics.

Required evidence: The selected accommodation provider's subcategory statistics and presetoption counts/percentages match Customer Portal's returned data, including reviews with no selected preset option. No per-room aggregation or real-time update is required.

2.7.3. Ultimo

ID
PP-RATINGU01
PP-RATINGU02

Requirement
Send an on-demand Kafka request identifying the accommodation provider and the required Overall/subcategory rating statistics and rating counts to Customer Portal, including preset-option counts and percentages where applicable. Collect its correlated response on another Kafka receive channel. This contract supports the partner's modular monolith or microservice implementation.
Display the returned statistics and resend failed Kafka requests under the integration policy. Do not require automatic rating-change events, realtime review synchronization or continuous statistic pushes.

Required evidence: The receptionist requests provider-level statistics, receives the corresponding Kafka response and displays it; a failed request is resent. Review edits affect subsequent requested results under the agreed statistical rules. No unsolicited real-time rating push is expected.
2.8. Premium discount packages and room policy selection
The receptionist manages discounts through the provider's one account. The term Premium is used consistently; there is no separate Platinum or other non-standard membership.

Page 12


2.8.1. Simplex

ID

Requirement

PP-DISCOUNTS01

Allow the receptionist to define multiple discount packages and select which policy applies to each room listing. A selected policy benefits Premium customers and stays in effect until that discount program is cancelled.

PP-DISCOUNTS02

Obtain relevant customer membership/order information from Customer Portal and provide the selected room-policy information needed for booking/payment. Teams document the calculation, eligibility timing and effect of changing/cancelling policies on existing bookings.

Required evidence: The provider defines packages, assigns a room policy and cancels a program; eligible bookings use the agreed policy without inventing a per-booking discount program.

2.8.2. Medium
No additional Medium feature is defined for this group.

2.8.3. Ultimo
No additional Ultimo feature is defined for this group.

2.9 Provider paid PMS subscription and cross platform access
Each subscribing accommodation provider pays 200 USD per year to access customer and room data from any partnered platform. This is distinct from customer Premium membership. The two integrating squads agree PMS fields, identifiers, authorized operations and implementation responsibility in their contract; shared technical integration requirements still apply.

2.9.1. Simplex

ID PP-PMS-S01

Requirement
Support the provider's $200 annual PMS subscription through the selected third-party payment integration. The integrating squads document payment/service ownership and provider access implementation;
Persist and display the provider's subscription status and active period in the profile page.

Required evidence: Successful payment activates the provider's annual entitlement and visible status; unauthorized/unentitled data access is rejected; Shared fields and operations match the two-squad contract.
2.9.2. Medium
No additional Medium feature is defined for this group.

Page 13


2.9.3. Ultimo

ID PP-PMS-S02

Requirement
Permit the agreed cross-platform customer/room operations only while the premium membership is active. Access covers any partnered platform within the squads' agreed authorization and data scope.

2.10 Regional event message publication
Customer Portal owns event administration and individual-event favorites. It creates the topics; Provider Portal publishes; Customer Portal consumes and displays. The benefit remains activePremium-only. This is distinct from rating-statistics requests.

2.10.1. Simplex

ID

Requirement

Use the agreed partner event and city information for the event-notification PP-EVENT-S01 collaboration. Provider Portal does not take over event administration or
customer favorites.

PP-EVENT-S02

Respond to CP through REST API with two most highly rated accommodation providers in the City of the favorited event. For each provider, shows the price per night, logo URL, type, name, overall rating, and accommodation provider’s name.

Required evidence: The partner contract distinguishes CP event/topic ownership from PP publication responsibility.
2.10.2. Medium

ID

Requirement

PP-EVENT-M01

Respond to CP through real-time socket message with two most highly rated accommodation providers in the City of the favorited event.

2.10.3. Ultimo

ID

Requirement

PP-EVENT-U01 (bonus)

Publish the regional-event notification message to the Kafka topic created by CP, including event information, location, and two most highly rated accommodation providers.

PP-EVENT-U02 (bonus)

Coordinate publication and delivery with Customer Portal for immediate notification when an event is ongoing or favored within two months before its start; notify earlier favorites two months before the event. Customer Portal consumes/displays only to eligible active Premium event favorites.

Page 14


Required evidence: PP publishes on the CP-created topic; the partner receives the required information/search link and displays it to the correct Premium recipients at the confirmed immediate/two-month times.
3. Subsystem Exchange Responsibilities
Use the following responsibility map to agree the API contract with the partner. Feature-specific rules and the selected integration transport apply to each exchange.
Room search, catalogue and availability Provides Authoritative matching room/provider summaries/details, quantities, images, amenities and relevant-shard FTS retrieval. Consumes CP customer search criteria and relevant provider/room/query context. Partner reference Customer Portal
Reservations, customer eligibility and booking outcomes Provides Authoritative booking/reservation services and references, accommodation-provider review eligibility, receptionist decisions, cancellation and inventory outcomes; Ultimo booking requests continue through a redundant service when the primary fails. Consumes CP customer, relevant membership, selected-room, quantity, tourist and agreed booking details. Partner reference Customer Portal
Monetary order and status Provides Receptionist booking approval/cancellation and the actual status of the provider's separate return payout at Medium; Escrow payment is implemented in Ultimo. Consumes Customer-to-provider sandbox payment confirmation and reference before the Medium booking order, plus authorized customer cancellation requests. With Ultimo escrow, consume the captured-held-payment reference before beneficiary review. Partner reference Customer Portal
Reviews and rating statistics Provides On-demand Kafka statistics requests identifying the accommodation provider and agreed scope, with request/response correlation; no real-time rating push is required. Consumes Customer Portal-owned accommodation-provider reviews and partner-calculated provider-level statistics, with the applicable Overall/subcategory scores, rating counts and preset-option counts/percentages. Partner reference Customer Portal
Premium discounts Provides Defined packages, selected room-policy data and agreed calculation/eligibility behavior. Consumes Relevant customer membership and order information from CP. Partner reference Customer Portal
Page 15


Regional-event notifications Provides Kafka notification publication with event information/location and CP event-city room-search link at agreed times. Consumes CP-administered event details, topic identifiers and coordination information; CP owns favorites and display. Partner reference Customer Portal Cross-ecosystem PMS Provides Authorized provider entitlement and only squad-agreed room/customer operations/data; implementation ownership agreed by the two integrating squads. Consumes Authorized data from any partnered platform through the shared PMS under the twosquad contract. Partner reference Customer Portal, partnered Squad(s), and shared PMS
Page 16
