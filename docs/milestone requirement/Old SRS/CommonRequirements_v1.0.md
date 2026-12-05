# RoomScanner — Common Technical Requirements (Milestone 1)

> **Auto-converted from `CommonRequirements_v1.0.pdf`** for AI/text access (15 pages). The PDF remains the source of truth; tables/layout are flattened to text here.

---

Milestone 1 submission date: 4 Dec 2026 at 18:00
Milestone 2 submission date: 13 Jan 2027 at 18:00

Contents

1. Purpose and Scope ................................................................................................................... 2
2. Milestone 1 Design and Presentation ...................................................................................... 2
2.1. C4 Diagrams ........................................................................................................................ 3
3. Milestone 2 Implementation and Presentation ...................................................................... 4
4. Teamwork and Contribution .................................................................................................. 5
4.1. Project Board Stages ........................................................................................................... 5
4.2. Simplex Workflow, Records, and Contribution .................................................................. 6
4.3 Medium Timely Records and Typed Contracts ................................................................... 8
4.4 Ultimo Definition of Done and Board Discipline ................................................................ 8
4.5. Submission and Contribution Evidence .............................................................................. 8
5. Architecture and Technology .................................................................................................. 9
5.1. Backend Simplex N Tier ..................................................................................................... 9
5.2. Backend Medium Modular Monolith .................................................................................. 9
5.3. Backend Ultimo Microservices ......................................................................................... 10
5.4. Frontend Layer Rules at All Levels .................................................................................. 11
5.5. Frontend Simplex N Tier .................................................................................................. 11
5.6. Frontend Medium Modularized Components ................................................................... 12
5.7. Frontend Ultimo Headless Components ........................................................................... 12
6. Deployment ............................................................................................................................. 12
6.1 Simplex Single Machine .................................................................................................... 13
6.2 Medium Multiple Machines ............................................................................................... 13
6.3 Ultimo Five Machines per Team ........................................................................................ 13
7. System Integration ................................................................................................................. 14
7.1 Simplex Standalone Mock Integration ............................................................................... 14
7.2 Medium Authorized Partner REST APIs ........................................................................... 14
7.3 Ultimo Kafka Request and Response ................................................................................. 14
8. Penalty ..................................................................................................................................... 15

1. Purpose and Scope
This document defines the design and implementation milestones, contribution, teamwork,
architecture, a nd deployment requirements applied to a team. Use it to plan the project and
prepare evidence for assessment.
In this project, your squad will develop a Customer Portal Platform named RoomScanner to
enable booking accommodations for their travel at a particular country. Each squad is assigned a
sub-region (e.g., South East Asia, West Europe) and must select at least two countries to provide
the room booking services; accommodation providers offer rooms at locations in that country.
RoomScanner has two subsy stems: Customer Portal  (CP) and Provider Portal  (PP) are
separate subsystems forming one squad's ecosystem.  Each team is responsible for developing a
subsystem. The SRS of each subsystem is provided in separate files. One advanced requirement
is to provide a Cross-ecosystem operations with a shared P roperty Management System
(PMS) to store accommodations available for booking by all joined RoomScanner from
different squad(s) . An example in practice is  a room created in Booking.com is visible and
bookable in Agoda.
The feature groups below apply the approved complexity patterns to their domain roles. There is
no blanket rule that every tier accumulates: token formats, payment simulation and architectural
styles have explicit replacements.
For implementation details left unspecified, teams document fields, access scope, criteria, limits,
aggregation rules and failure behavior in their design and agreed API contract.
Simplex, Medium, and Ultimo identify feature -specific achievement requirements. Preserve
applicable behavior when refining a feature. Where a higher tier replaces an implementation,
demonstrate the replacement rather than both versions.
Choose technologies that support the selected architectures:
a) Frontend: React-based frameworks, such as React, Vite, or Next.js
b) Backend: Spring Boot, Nest.js, or Node.js with ExpressJS
c) Database: MySQL, MongoDB, or PostgreSQL;
d) Redis for Caching and Kafka for message-broker integrations and cross-
microservice communications;
e) Containerization: Docker and Docker Compose, for the required containerization.
f) Kubernetes is a bonus microservice orchestration tool.
2. Milestone 1 Design and Presentation
Milestone 1 presents the proposed subsystem design and its integration with the partner
subsystem. Submission dates are supplied by the lecturer; the relative deadlines below remain
applicable.
Select backend and frontend architecture levels independently. Apply each feature's stated tier
rules and replacements; do not assume that every higher -level feature or architecture re quires
every lower-level implementation.
ID Requirement
M1-D01
Submit the design report, a complete data model, and the required C4
diagrams stated in Section 2.1. Explain entities, relationships, and feature
coverage. Data-model completeness is assessed; justify database and
architectural decisions during the presentation.
M1-D02
Submit the Project Charter before Milestone 1. Prepare the milestone API
contract, GitHub task records, stand-up minutes, Sprint review evidence,
and accurate contribution declaration according to the Teamwork
requirements.
M1-P01 Ensure the data model supports required features through its entities, data,
and relationships.
M1-P02
Container Diagrams shall support tracing representative feature workflows
through frontend and backend layers, modules, services, and data stores,
along with partner and external-system interactions where applicable.

Optionally, you can document explanations of design decisions in your
report to consistently justify the submitted architecture diagrams and data
model during the interview.
M1-P03
Justify two advantages and two limitations from the architecture and data
model designs for each of the following software qualities:
maintainability, extensibility, resilience, scalability, security, and
performance. Use concrete examples from the proposed system to explain
each aspect's benefits and trade-offs.
M1-P04
Prepare professional, clearly organized, readable presentation materials,
including the data model, diagrams, report, and any slides. Use consistent
terminology and design details, and locate and display relevant files
smoothly during the presentation.

Required evidence: Design report and complete data model; the exact diagram set specified
under Architecture; presentation with feature traces and six quality -attribute justifications;
Project Charter; API contract and teamwork/contribution records. The Deployment task stage is
not required for Milestone 1.
2.1. C4 Diagrams
Each team submits one backend container diagram, one frontend container diagram, two
backend component diagrams, and two frontend component diagrams.
For these project diagrams, select the relevant N-Tier layer, module, or microservice as the
component-diagram focus. Show internal components and use clear boundaries for directly
connected subsystems, containers, and external systems.
ID Requirement
ARCH-D01
Use the C4 model and submit exactly one backend container diagram and
one frontend container diagram. Show frontend/backend overall
architecture, supporting infrastructure, data storage, partner connections,
and directly used external systems, clearly distinguishing subsystem
boundaries.
ARCH-D02
Submit exactly two backend component diagrams. Select two modules,
microservices, or N-Tier layers whose internal components
communicate with each other AND interact with the partner
subsystem AND an external system. Show relevant paths and receiving
elements.
ARCH-D03
Submit exactly two frontend component diagrams. For N-Tier, select UI
and hook layers; for modularized components, select two related business-
domain components or one business domain and one reusable components;
for headless components, select a business-domain component and its
headless component. Show communication paths and receiving elements.
ARCH-D04
Keep abstraction levels consistent. For component diagrams, detail internal
structures of a selected component. Show other containers, the partner
subsystem, and external systems as abstract containers with no internal
architecture.
ARCH-D05 Include brief component/container responsibilities, applied technology,
and communication channels applying REST, Socket, or Kafka protocols.
ARCH-D06 Make diagrams clear and consistent with the selected frontend/backend
architectures, and layer/module/service boundaries.

3. Milestone 2 Implementation and Presentation
Milestone 2 delivers the implemented subsystem and demonstrates its required features, partner
interfaces, selected architecture, and deployment. Except the API Contract, no report is required
in this Milestone.
ID Requirement
M2-D01
Submit the implementation, API contract, deployment evidence, and
teamwork/contribution records. Demonstrate the required feature
workflows and agreed partner interfaces in the deployed environment.

Include GitHub contribution evidence in the contribution declaration. Only
publish the repository within 24 hours before the deadline to extract the
GitHub usage report. Map the full name of each member to their GitHub
username in the repository.
M2-D02 Submit the squad's final deliverable with items stated in M2-D01 as a ZIP
file on GitHub.
ID Requirement
M2-P01
During the interview, each member is required to justify the advantages
and limitations of the delivered architecture and implementation. Use
concrete examples to explain the selected approaches' benefits, trade-offs,
and constraints.
M2-P02
Explain how the system functions while demonstrating required features,
including end-to-end workflows, processing, selected algorithms, data
exchanges, outputs, and interactions with partner subsystems or external
systems where applicable.
M2-P03
Explain the implemented frontend and backend architectures, main
component responsibilities, communication, and rationale behind the
architectural decisions.
M2-P04
Prepare and verify the demonstration environment and demo data before
presenting. The demonstration must run without unexpected bugs that
disrupt features or cause incorrect results, including crashes, unhandled
errors, broken workflows, or incorrect outputs.

Required evidence: Running deployed subsystem; successful feature and integration
demonstrations; source and documentation in GitHub; updated design materials; API contracts;
contribution and teamwork records; squad final-deliverable ZIP submitted to Canvas.
4. Teamwork and Contribution
Manage the project in GitHub throughout each milestone. Use the workflow stages below, with
Documentation as a supporting column for records rather than a replacement for task review,
staging, or completion.
Every Squad must maintain an API-contract as a separate repository of the Squad’s organization
to communicate services that each team provides to the other. The deadline is 18:00 on Friday of
the second week before the Milestone submission. For example, Milestone 1 dues on Week 6,
thus the API contract must be uploaded before 18:00 on Friday of Week 4. Submission of Peer
review, contribution declaration, and standup meeting minutes deadlines are relative to their
stated events.
4.1. Project Board Stages
Stage Expectation
Product Backlog
Include all identified features, enhancements, bug fixes, and technical
tasks. Continuously refine and prioritize them so the most valuable work is
addressed first.
Sprint Backlog
Select Product Backlog items for the Sprint and divide them into
manageable tasks. From this stage onward, every task must have an
assignee, deadline, cost/effort estimate, and Definition of Done as
checklist items.
Stage Expectation
In-Progress
Move a task here when development, testing, documentation, or
implementation begins. Update its status regularly and communicate issues
affecting completion.
Review Move completed work here for peer review. Appoint a reviewer into the
task. Address reviewer feedback before moving to the next stage.
Staging After successful review, integrate the work into the subsystem or
ecosystem. Verify correct interactions and absence of regressions.
Deployment
Containerize the application, include completed functionality in the
Dockerized deployment, and verify successful execution in the target
environment. This stage is not required for Milestone 1.
Done
Complete development, testing, review, integration, and required
documentation. Satisfy acceptance criteria and make the work ready for
demonstration or release; apply the Milestone 1 Deployment exemption.
Documentation
Maintain documentation records, including the API contract as a separate
task and at least two stand-up records per week covering each member's
completed work, ongoing work, and blockers.

4.2. Simplex Workflow, Records, and Contribution
ID Requirement
TW-S01
Use GitHub frequently to manage versions of documentation, diagrams,
and code, and use GitHub Project Board to organize development tasks
into the defined stages.
TW-S02
Maintain one GitHub Organization for the squad. Organize the API
contract and both teams' project repositories within that shared
organization.
TW-S03 Follow the stage expectations. From Sprint Backlog onward, give every
task an assignee, deadline, and cost/effort estimate
TW-S04
Document at least two stand-up meetings each week. Every record must
state each member's completed tasks (did), ongoing work (do), and
blocking tasks or conditions (blocks). Upload meeting minutes to GitHub
Project Board within 24 hours after each meeting.

If the squad experiences system integration issues during the retrospective
meeting with the lecturer, the meeting minutes documenting blocking tasks
will be analyzed. Any team missing this declaration or responsible for the
delay will receive a penalty on their teamwork score.
ID Requirement
TW-S05
Conduct a Retrospective and Review at each Sprint's end to demonstrate
completed features and evaluate outcomes. Identify effective practices,
barriers, risks, and improvements. The Lecturer will arrange one session
with the entire Squad on the week before the milestone submission.
TW-S06
For each milestone, document every API supplied to the partner: endpoint,
protocol, brief description, and abstract request/response objects. Record
the contract as a separate repository in the Squad GitHub Organization by
Friday of Week N−2 for submission in Week N; for example, Week 6
submission requires Friday Week 4 documentation of the API contract.
TW-S07
Each member must contribute sufficiently to the team's design and
development tasks according to the contribution requirements below:

Producing recognizable deliverables or providing substantial feedback to
ALL of the following tasks:

1. Design Data Model
2. Design System Architecture
3. UX/UI Design
4. Technical Report
5. Specialized in Frontend OR Backend OR Full Stack Development

For development tasks, each member is expected to contribute either to
individual or pair programming. The amount of fair contribution is
determined by the complexity of the supported features and average
workload of the entire team. Final contribution assessment and weight
distribution of grades for group assignments will be made at the
discretion of the course coordinator.

If there has been a problem with group members not completing their
allocated tasks, assign another task at a smaller scale and achievable
within 48 hours. After this period, if the member does not submit a
deliverable with acceptable quality, inform your Course Coordinator
as soon as possible so staff can intervene before the problem escalates.
TW-S08
Each member must submit peer-review feedback of maximum one A4
page within 48 hours after the milestone submission deadline. Rate the
performance of each team member with a scale of 1 to 5, with 5 as “highly
satisfied”. Justify your evaluation for each member.
TW-S09
For each milestone, submit a contribution declaration accurately
reflecting every member's contribution and the team’s Project Charter.
Report any incorrect information to the Lecturer/Instructor within 24 hours
after submission.

4.3 Medium Timely Records and Typed Contracts
ID Requirement
TW-M01
For every API endpoint, document JSON request and response structures,
including fields and their data types. This adds typed detail to the Simplex
abstract request/response contract.
TW-M02
Assign the reviewer alongside the owner on every review task. Every
Reviewed Task documents how the owner addresses the feedback of the
reviewer.
TW-M03
Completely satisfy TW-S07, TW-S08, and TW-S09: sufficient
contribution, peer-review feedback, and accurate contribution declarations
with their deadlines.

4.4 Ultimo Definition of Done and Board Discipline
ID Requirement
TW-U01
Give every task a checkbox Definition of Done covering all completion
conditions, including testing, review actions in both milestones. In
Milestone 2, include deployment Stage for every development task and
deployment requirement in the Definition of Done. Complete all
applicable items before moving the task to Done.
TW-U02
A Done task is invalid if it skipped required workflow or has an
incomplete Definition of Done. Invalid tasks must be strictly less than 10%
of all tasks moved to Done during the milestone. The Milestone 1
Deployment exemption does not make a task invalid.
TW-U03
Use GitHub Project Board frequently throughout the milestone for
development, communication, and design tasks. Keep information and
status accurate and frequently updated.
TW-U04
Document JSON request and response structures, field types, and example
JSON objects for every API endpoint. This adds examples to the Medium
typed contract.
TW-U05
Satisfy TW-S05, TW-M01, and TW-M03: Sprint Retrospective/Review,
timely stand-up uploads, and assignment of reviewers alongside task
owners.
TW-U06 Completely satisfy TW-S07, TW-S08, and TW-S09, including their
contribution, peer-review, declaration, and correction obligations.

4.5. Submission and Contribution Evidence
Calculate invalid Done tasks as (invalid Done tasks ÷ all tasks moved to Done during the
milestone) × 100. A result of 10% or more does not satisfy TW-U02. A similar proportion is
applied for all tasks from In Progress to Done to calculate tasks with invalid assignee, deadline,
and effort estimations. Preserve evidence that supports the workflow and checklist review.
ID Requirement
TW-E01
Include proof of GitHub contribution in the Contribution Declaration
Sheet. If a GitHub username does not contain both the member's first name
and last name, state that member's full name.
TW-E02 Set repositories public to collect GitHub contribution evidence, publishing
them no earlier than 24 hours before submission.
TW-E03 Submit the squad's final deliverable ZIP file on GitHub.
TW-E04 Submit the Project Charter before Milestone 1.
5. Architecture and Technology
Select the backend and frontend levels independently; for example, an Ultimo backend may use
a Medium frontend. Deploy the frontend and backend as separate systems, with neither
embedded inside the other.
N-Tier, modular monolith, and microservice backend styles are alternatives. Frontend styles also
replace the lower-level style; common layer rules and explicitly referenced component
requirements still apply.
5.1. Backend Simplex N Tier
ID Requirement
BE-S01 Use N-Tier architecture. Give each layer a designated concern and group
classes for that concern across business features.
BE-S02
Separate presentation, business logic, and data access. Implement
repositories that define and execute reusable queries, separating query
execution from Data Access Objects (DAOs).
BE-S03 Organize concerns outside the tiers separately, including cookie
configuration, security implementations, and request filters.
BE-S04 Endpoints to Backend Services must be provided using REST API
Architecture.

5.2. Backend Medium Modular Monolith
ID Requirement
BE-M01
Use a modular monolith. Give each module a bounded context for a
business feature or related feature group, with its internal N-Tier layers or
another suitable pattern.
ID Requirement
BE-M02
Enforce module layer access: presentation communicates with business
logic, which uses repository/data-access functionality. Presentation must
not call repository functions directly.
BE-M03
Provide external service APIs for interactions with other modules. Any
service used by other modules AND internal module is also placed in an
external service API.

Internal service APIs accessible only to the module's presentation layer
and internal services. Other modules must not access internal APIs.
BE-M04
Expose internal and external service APIs through interfaces. Presentation
and other modules must use the appropriate interfaces rather than directly
accessing business-logic implementations.
BE-M05 Return only the data required by frontend requests with Data Transfer
Objects (DTOs); do not expose unrelated or unnecessary sensitive data.
BE-M06
Separate internal and external DTOs. Other modules may access external
DTOs, while internal DTOs remain accessible only within their owning
module.
BE-M07 Shard Primary Resource data and execute queries against relevant shards.
BE-M08
Apply backend caching with Redis to reduce repeated retrieval or
computation. Identify cached data, its access path, and the expiry or
invalidation behavior used to keep cached results appropriate after
underlying changes.

5.3. Backend Ultimo Microservices
ID Requirement
BE-U01
Use microservices with bounded contexts for specific business capabilities
or related capability groups. Internally, a service may use N-Tier layers,
business-capability modules satisfying BE-M01 to BE-M06 requirements,
or another suitable pattern.
BE-U02
Communicate among microservices through the Kafka message broker.
API Gateway routing does not replace this broker-based inter-service
communication.
BE-U03 Give each microservice ownership of its database or databases and a
database connection string specific to that microservice.
BE-U04
Rate-limit requests entering the microservice system. Define the request
scope, configured threshold, time window, and response when the limit is
exceeded.
ID Requirement
BE-U05 Use an API Gateway as a controlled entry point that routes requests to
appropriate backend microservices.
BE-U06
Use service discovery to locate available microservice instances. Protect
against untrusted services to access the service discovery by enforcing
credentials on connection. The API gateway must use discovered service
information when routing REST requests.
BE-U07
Handle unavailable backend destinations in a controlled manner through
the gateway and service-discovery design, including when no suitable
instance is available.
BE-U08
Apply circuit breakers to fail fast for unavailable login service, probe
service status, and automatically resume routing to healthy or recovered
services.
BE-U09 Communicate with other ecosystems through the Property Management
System using a message broker such as Kafka.

5.4. Frontend Layer Rules at All Levels
ID Requirement
FE-L01 Organize the frontend into identifiable UI, hook, and service layers,
including within component packages where applicable.
FE-L02
Use the UI layer for rendering, presentation, and user interaction. Obtain
behavior and data through the hook layer; do not implement backend
communication directly in UI rendering code.
FE-L03 Use the hook layer to coordinate behavior, state access, and service calls.
FE-L04 Encapsulate backend API communication and request/response handling
in the service layer.
FE-L05
If global state management is used, place stores, shared-state definitions,
and update logic in a separate state-management layer. Hooks coordinate
UI access to that layer.

5.5. Frontend Simplex N Tier
ID Requirement
FE-S01
Use N-Tier frontend architecture, grouping code by concern across
business features. Include Page, Component, Hook, and Service layers,
plus a separate Global State Management layer when global state is used.
FE-S02 Organize utilities and configuration outside those layers separately.
ID Requirement
FE-S03
Provide a shared REST HTTP helper class supporting GET, POST, PUT,
PATCH, and DELETE, including headers and request bodies. Component
services must use it for corresponding REST requests.

5.6. Frontend Medium Modularized Components
ID Requirement
FE-M01
Common display elements, such as buttons and labels, should be defined
as configurable reusable components in a separate folder, enabling pages
to reuse their styles.
FE-M02
Package each reusable component's HTML/JSX presentation,
subcomponents, service calls, event handlers, and CSS where applicable.
Place these elements in separate files within the package instead of one
component JavaScript file.
FE-M03
Preserve UI, hook, and service separation within component packages. Put
backend calls in service files, coordinate behavior through hooks, and keep
presentation in UI files and global state in its separate layer.

5.7. Frontend Ultimo Headless Components
ID Requirement
FE-U01
Apply headless UI components to at least two common UI elements from
FE-M01 and two business components from FE-M02 that share templates
or actions. Allow their presentation to be customized for the page context.
FE-U02
Separate reusable behavior from page-specific rendering while preserving
UI, hook, and service boundaries, with global state in its separate layer
when used.

6. Deployment
A machine is a distinct physical PC or VM instance. Network-connect deployed machines so
that components can perform the required workflows.
The following detailed machine allocation reflects the lecturer-approved values.
Frontend/backend separation and each explicitly applicable containerization requirement remain
relevant.
6.1 Simplex Single Machine
ID Requirement
DEP-S01 The entire ecosystem, including both teams' subsystems and supporting
services, may be deployed on one machine.

6.2 Medium Multiple Machines
ID Requirement
DEP-M01
Distribute the system across multiple connected physical PCs or VMs. For
example, the frontend and backend of RB are in one machine; the frontend
and backend of RM are in another machine. The subsystems communicate
through the network to provide the required functionality.
DEP-M02 Dockerize all monoliths/microservices, databases, caches and the frontend.

6.3 Ultimo Five Machines per Team
Each team uses at least five distinct machines. Machines 1–3 are dedicated to that team;
Machines 4 and 5 may be shared. If both teams use this allocation and share Machines 4 and 5,
the squad uses at least eight distinct machines: four backend, two frontend, one shared
infrastructure, and one shared PMS machine.
ID Requirement
DEP-U01 Deploy each team's microservice system on at least five distinct machines
using the allocation below.
DEP-U02
Use Machines 1 and 2 for the team's backend microservices. Their
databases and/or caches may optionally be hosted on those backend
machines.
DEP-U03 Use Machine 3 for the team's frontend, separately from its backend
machines.
DEP-U04 Use Machine 4 for Kafka, the API Gateway, and Service Discovery
together. The two teams may share this machine.
DEP-U05
Use Machine 5 for the Property Management System and, where
applicable, its supporting database and/or cache. The two teams and
partner squad(s) must share this machine.
DEP-U06 Bonus: use Kubernetes to orchestrate communication among the frontend,
microservices, infrastructure, and Kafka message broker.

7. System Integration
The host subsystem is the assessed team's subsystem; the partner is the other team's subsystem
in the same squad. Respect each subsystem's authoritative data and service ownership.
Partner contracts must agree on supplied data, operations, messages, outcomes, and
responsibility boundaries. Document unspecified implementation details in the API contract.
Apply the transport prescribed by the selected integration level and any explicit feature-specific
Kafka requirement.
Actual-partner REST replaces the permission to demonstrate against mocks when Medium
integration is selected. Ultimo service integration uses Kafka request/response rather than
requiring duplicate REST implementations of the same interaction.
7.1 Simplex Standalone Mock Integration
ID Requirement
INT-S01 Provide backend APIs needed to enable the partner subsystem's
functionality, as specified by the functional requirements.
INT-S02
The host may consume services from standalone mock backend or
infrastructure applications simulating the partner backend and its service
responses.

7.2 Medium Authorized Partner REST APIs
ID Requirement
INT-M01 Request and consume the actual partner subsystem's data through REST
APIs.
INT-M02 Provide the actual partner with the data and services required by the
functional specification.
INT-M03 Authenticate and authorize access to partner-integration APIs. Allow only
the trusted partner subsystem and reject requests from untrusted systems.

7.3 Ultimo Kafka Request and Response
ID Requirement
INT-U01 Provide services to and consume services from the actual partner
subsystem through Kafka, according to the functional requirements.
INT-U02 Give every Kafka service request a send channel and a receive channel.
Associate every received response with the request that originated it.
INT-U03 If a Kafka service request fails, the requesting host must resend it through
Kafka.

8. Penalty
P1) NOT using GitHub frequently during the project to manage different deliverable versions
and project management results in up to 10 points penalty of your assessment grade.
P2) In your Contribution Declaration Sheet, submit the proof of GitHub contribution. You will
need to set your repository to public to collect the contribution data. State the name of every
member if the GitHub username does not contain your first name AND last name. Only publish
your repository at most 24 hours before submission. Missing the GitHub contribution results in
3 points penalty.
P3) NOT submitting the zip file of your squad's final deliverable on GitHub results in 3 points
penalty.
P4) NOT submitting the Project Charter before Milestone 1 results in 2 points penalty.
