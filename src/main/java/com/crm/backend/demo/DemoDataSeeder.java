package com.crm.backend.demo;

import com.crm.backend.activity.Activity;
import com.crm.backend.activity.ActivityRepository;
import com.crm.backend.activity.ActivityType;
import com.crm.backend.audit.AuditLogRepository;
import com.crm.backend.auth.User;
import com.crm.backend.company.Company;
import com.crm.backend.company.CompanyRepository;
import com.crm.backend.customer.Customer;
import com.crm.backend.customer.CustomerRepository;
import com.crm.backend.email.Email;
import com.crm.backend.email.EmailRepository;
import com.crm.backend.email.EmailStatus;
import com.crm.backend.lead.Lead;
import com.crm.backend.lead.LeadRepository;
import com.crm.backend.lead.LeadStatus;
import com.crm.backend.task.Task;
import com.crm.backend.task.TaskPriority;
import com.crm.backend.task.TaskRepository;
import com.crm.backend.task.TaskStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Seeds a realistic, self-contained dataset for the shared demo account.
 *
 * <p>All rows belong to the demo user, so the existing per-user isolation
 * rules keep them invisible to every real account. {@link #seedIfEmpty} seeds
 * when the demo owns nothing at all and refreshes a dataset that has aged out
 * of the current month (both idempotent, safe to call on every demo login);
 * {@link #resetAndSeed} wipes the demo's rows first so visitors can always get
 * a pristine dataset back.</p>
 */
@Component
public class DemoDataSeeder {

    private final CompanyRepository companyRepository;
    private final CustomerRepository customerRepository;
    private final LeadRepository leadRepository;
    private final TaskRepository taskRepository;
    private final ActivityRepository activityRepository;
    private final EmailRepository emailRepository;
    private final AuditLogRepository auditLogRepository;

    public DemoDataSeeder(CompanyRepository companyRepository,
                          CustomerRepository customerRepository,
                          LeadRepository leadRepository,
                          TaskRepository taskRepository,
                          ActivityRepository activityRepository,
                          EmailRepository emailRepository,
                          AuditLogRepository auditLogRepository) {
        this.companyRepository = companyRepository;
        this.customerRepository = customerRepository;
        this.leadRepository = leadRepository;
        this.taskRepository = taskRepository;
        this.activityRepository = activityRepository;
        this.emailRepository = emailRepository;
        this.auditLogRepository = auditLogRepository;
    }

    /** True when the demo owns no records at all — the only state we seed into. */
    public boolean isEmpty(User demo) {
        Long userId = demo.getId();
        return customerRepository.countByUserId(userId) == 0
                && leadRepository.countByUserId(userId) == 0
                && companyRepository.countByUserId(userId) == 0
                && taskRepository.countByUserId(userId) == 0
                && activityRepository.findByUserIdOrderByCreatedAtDesc(userId).isEmpty()
                && emailRepository.countByUserId(userId) == 0;
    }

    /**
     * Seeds the full dataset when the demo has nothing; refreshes it when it
     * has aged out of the current calendar month.
     *
     * <p>Sample rows are dated relative to the moment they are seeded, so a
     * dataset seeded in an earlier month eventually leaves every bucket of the
     * six-month revenue chart empty (the dashboard would show $0 revenue and
     * stale activities). Re-seeding on entry keeps the public demo meaningful
     * without manual maintenance. Only natural aging triggers it: a dataset
     * that already contains a lead from the current month — or that a visitor
     * emptied themselves — is left alone, so a visitor's own edits are never
     * silently discarded by someone else logging in.</p>
     */
    public void seedIfEmpty(User demo) {
        if (isEmpty(demo)) {
            seed(demo);
        } else if (isStale(demo)) {
            resetAndSeed(demo);
        }
    }

    /** True when no lead was created in the current calendar month. */
    private boolean isStale(User demo) {
        List<Lead> leads = leadRepository.findByUserIdOrderByIdDesc(demo.getId());
        if (leads.isEmpty()) {
            // Nothing to age: a visitor cleared the pipeline themselves.
            return false;
        }
        LocalDateTime monthStart = YearMonth.now().atDay(1).atStartOfDay();
        boolean hasCurrentMonthLead = leads.stream()
                .map(Lead::getCreatedAt)
                .anyMatch(createdAt -> createdAt != null && !createdAt.isBefore(monthStart));
        // Freshly seeded data always contains a lead from the current month;
        // a dataset from an earlier month never does.
        return !hasCurrentMonthLead;
    }

    /** Deletes every demo-owned row and seeds a pristine dataset. */
    public void resetAndSeed(User demo) {
        Long userId = demo.getId();
        emailRepository.deleteAll(emailRepository.findByUserIdOrderBySentAtDesc(userId));
        activityRepository.deleteAll(activityRepository.findByUserIdOrderByCreatedAtDesc(userId));
        taskRepository.deleteAll(taskRepository.findByUserIdOrderByDueDateAsc(userId));
        leadRepository.deleteAll(leadRepository.findByUserIdOrderByIdDesc(userId));
        // Customers reference companies, so they must go first.
        customerRepository.deleteAll(customerRepository.findByUserIdOrderByCreatedAtDesc(userId));
        companyRepository.deleteAll(companyRepository.findByUserIdOrderByNameAsc(userId));
        auditLogRepository.deleteAll(auditLogRepository.findByUserIdOrderByIdDesc(userId));
        seed(demo);
    }

    private void seed(User demo) {
        LocalDateTime now = LocalDateTime.now();

        // --- Companies -----------------------------------------------------
        Company novaTech = company(demo, "NovaTech Solutions", "Software");
        Company bluePeak = company(demo, "BluePeak Financial", "Financial Services");
        Company horizon = company(demo, "Horizon Health Group", "Healthcare");
        Company sterling = company(demo, "Sterling & Co.", "Retail");
        Company arcadia = company(demo, "Arcadia Media", "Media & Advertising");
        Company vertex = company(demo, "Vertex Logistics", "Transportation");

        // --- Contacts ------------------------------------------------------
        Customer amelia = customer(demo, "Amelia Hart", "amelia.hart@novatech.io",
                "+1 415 555 0134", novaTech, "VP of Engineering", "Active",
                "Primary champion for the enterprise rollout. Prefers async updates.");
        Customer daniel = customer(demo, "Daniel Okafor", "daniel.okafor@bluepeak.com",
                "+1 212 555 0177", bluePeak, "Chief Financial Officer", "Active",
                "Approves budgets above $25k. Quarterly review cadence.");
        Customer sofia = customer(demo, "Sofia Reyes", "sofia.reyes@horizonhealth.org",
                "+1 617 555 0119", horizon, "Director of Operations", "Active",
                "Rolling out to 12 clinics in Q1. Needs SSO.");
        Customer james = customer(demo, "James Whitfield", "james@sterlingco.com",
                "+44 20 7946 0912", sterling, "Head of Merchandising", "Lead",
                "Met at RetailConnect 2026. Budget confirmed for next season.");
        Customer priya = customer(demo, "Priya Natarajan", "priya@arcadiamedia.tv",
                "+1 310 555 0146", arcadia, "Marketing Director", "Active",
                "Runs quarterly campaigns; heavy user of the email log.");
        Customer lucas = customer(demo, "Lucas Fernandes", "lucas@vertexlogistics.com",
                "+1 305 555 0188", vertex, "Chief Operating Officer", "Active",
                "Wants route analytics before signing the renewal.");
        Customer emma = customer(demo, "Emma Lindqvist", "emma.lindqvist@novatech.io",
                "+46 8 555 0123", novaTech, "Product Manager", "Lead",
                "Evaluating the analytics add-on for her product area.");
        Customer noah = customer(demo, "Noah Campbell", "noah.campbell@bluepeak.com",
                "+1 212 555 0165", bluePeak, "Head of Partnerships", "Active",
                "Introduced by Daniel. Interested in API access.");
        Customer chika = customer(demo, "Chika Tanaka", "chika.tanaka@horizonhealth.org",
                "+1 617 555 0102", horizon, "Procurement Lead", "Lead",
                "Security questionnaire in progress — follow up next week.");
        Customer marco = customer(demo, "Marco Bianchi", "marco.bianchi@arcadiamedia.tv",
                "+1 310 555 0193", arcadia, "Executive Producer", "Active",
                "Prefers phone calls over email.");

        // --- Pipeline (spreads across all six stages for charts + DnD) -----
        lead(demo, "Enterprise renewal — NovaTech", "NovaTech Solutions",
                "24000", LeadStatus.NEW, now.minusDays(3));
        lead(demo, "API platform rollout — Vertex", "Vertex Logistics",
                "9500", LeadStatus.NEW, now.minusDays(6));

        lead(demo, "Analytics add-on — BluePeak", "BluePeak Financial",
                "15000", LeadStatus.CONTACTED, now.minusDays(12));
        lead(demo, "Clinic network rollout — Horizon", "Horizon Health Group",
                "32000", LeadStatus.CONTACTED, now.minusDays(16));
        lead(demo, "Loyalty program — Sterling", "Sterling & Co.",
                "8000", LeadStatus.CONTACTED, now.minusDays(9));

        lead(demo, "Data warehouse migration — BluePeak", "BluePeak Financial",
                "46000", LeadStatus.QUALIFIED, now.minusDays(21));
        lead(demo, "Fleet tracking — Vertex", "Vertex Logistics",
                "27500", LeadStatus.QUALIFIED, now.minusDays(26));

        lead(demo, "CRM expansion — Arcadia", "Arcadia Media",
                "18500", LeadStatus.PROPOSAL, now.minusDays(8));
        lead(demo, "Seasonal campaign suite — Sterling", "Sterling & Co.",
                "12000", LeadStatus.PROPOSAL, now.minusDays(14));
        lead(demo, "Security audit — Horizon", "Horizon Health Group",
                "21000", LeadStatus.PROPOSAL, now.minusDays(19));

        // Won deals are spread over the last six months so the revenue chart
        // and monthly stats render a realistic curve. The most recent win is
        // clamped into the current calendar month: a plain "10 days ago"
        // crosses into the previous month during the first days of a month,
        // which would leave the current-month bucket (and the dashboard's
        // "revenue this month") empty.
        lead(demo, "Team workspace seats — NovaTech", "NovaTech Solutions",
                "32000", LeadStatus.WON,
                now.minusDays(Math.min(10, now.getDayOfMonth() - 1L)));
        lead(demo, "Support portal — Horizon", "Horizon Health Group",
                "26500", LeadStatus.WON, now.minusDays(38));
        lead(demo, "Retail analytics — Sterling", "Sterling & Co.",
                "14000", LeadStatus.WON, now.minusDays(45));
        lead(demo, "Marketing automation — Arcadia", "Arcadia Media",
                "19500", LeadStatus.WON, now.minusDays(72));
        lead(demo, "Payments integration — BluePeak", "BluePeak Financial",
                "41000", LeadStatus.WON, now.minusDays(100));
        lead(demo, "Route optimization — Vertex", "Vertex Logistics",
                "23000", LeadStatus.WON, now.minusDays(130));
        lead(demo, "Onboarding program — NovaTech", "NovaTech Solutions",
                "17500", LeadStatus.WON, now.minusDays(155));

        lead(demo, "Legacy CRM replacement — Sterling", "Sterling & Co.",
                "11000", LeadStatus.LOST, now.minusDays(33));
        lead(demo, "Ad attribution — Arcadia", "Arcadia Media",
                "7500", LeadStatus.LOST, now.minusDays(48));

        // --- Tasks (reference contacts by id) ------------------------------
        task(demo, amelia, "Send security questionnaire", "Collect SOC 2 report and send it back to Chika.",
                TaskStatus.TODO, TaskPriority.HIGH, now.plusDays(2));
        task(demo, daniel, "Prepare renewal quote", "Draft the Q1 renewal at current seat count + 10%.",
                TaskStatus.IN_PROGRESS, TaskPriority.URGENT, now.plusDays(1));
        task(demo, sofia, "Schedule SSO workshop", "Walk the clinic IT team through SAML setup.",
                TaskStatus.TODO, TaskPriority.MEDIUM, now.plusDays(5));
        task(demo, james, "Follow up after RetailConnect", "Send the deck and propose a pilot for two stores.",
                TaskStatus.TODO, TaskPriority.HIGH, now.minusDays(1));
        task(demo, priya, "Review campaign export", "Check the email log export before the quarterly review.",
                TaskStatus.IN_PROGRESS, TaskPriority.MEDIUM, now.plusDays(3));
        task(demo, lucas, "Route analytics demo", "Show the new route dashboards to the ops team.",
                TaskStatus.TODO, TaskPriority.HIGH, now.plusDays(7));
        task(demo, emma, "Share analytics add-on pricing", "Tiered pricing based on tracked events.",
                TaskStatus.DONE, TaskPriority.MEDIUM, now.minusDays(4));
        task(demo, noah, "Draft API access agreement", "Include rate limits and sandbox credentials.",
                TaskStatus.DONE, TaskPriority.LOW, now.minusDays(6));
        task(demo, marco, "Confirm onboarding dates", "Two sessions, 45 minutes each.",
                TaskStatus.TODO, TaskPriority.LOW, now.plusDays(10));

        // --- Activities (recent, for the dashboard feed) --------------------
        activity(demo, amelia, "Discovery call with NovaTech", "Confirmed 200 seats for the renewal.",
                ActivityType.CALL, now.minusDays(1).minusHours(3));
        activity(demo, daniel, "Sent renewal proposal", "Proposal shared for finance review.",
                ActivityType.EMAIL, now.minusDays(2).minusHours(1));
        activity(demo, sofia, "Onboarding workshop", "Trained 12 clinic admins on import flows.",
                ActivityType.MEETING, now.minusDays(3).minusHours(5));
        activity(demo, james, "Met at RetailConnect", "Interested in a two-store pilot next quarter.",
                ActivityType.NOTE, now.minusDays(5));
        activity(demo, priya, "Quarterly campaign sync", "Discussed Q1 email cadence and reporting.",
                ActivityType.MEETING, now.minusDays(6).minusHours(2));
        activity(demo, lucas, "Follow-up call", "Route analytics demo scheduled for next week.",
                ActivityType.CALL, now.minusDays(7).minusHours(4));
        activity(demo, chika, "Security questionnaire received", "12 questions for our compliance team.",
                ActivityType.EMAIL, now.minusDays(8));
        activity(demo, emma, "Pricing review", "Walked through tiers; waiting on her VP.",
                ActivityType.MEETING, now.minusDays(9).minusHours(6));
        activity(demo, noah, "Partnership intro call", "Referred by Daniel at BluePeak.",
                ActivityType.CALL, now.minusDays(11));
        activity(demo, marco, "Kickoff notes", "Production starts in two weeks; 45-min sessions booked.",
                ActivityType.NOTE, now.minusDays(13).minusHours(2));

        // --- Email log -----------------------------------------------------
        email(demo, amelia, "Renewal terms for NovaTech", "Hi Amelia, here are the renewal terms for 200 seats.",
                EmailStatus.OPENED, now.minusDays(1));
        email(demo, daniel, "Q1 renewal proposal", "Daniel, the full proposal is attached for your review.",
                EmailStatus.REPLIED, now.minusDays(2));
        email(demo, sofia, "SSO workshop agenda", "Draft agenda for Thursday's SSO workshop.",
                EmailStatus.SENT, now.minusDays(3));
        email(demo, james, "RetailConnect follow-up", "Great meeting you — deck attached as promised.",
                EmailStatus.OPENED, now.minusDays(5));
        email(demo, chika, "Security questionnaire", "Our team is preparing answers for all 12 questions.",
                EmailStatus.SENT, now.minusDays(8));
        email(demo, priya, "Campaign reporting export", "Export of the last quarter's email performance.",
                EmailStatus.RECEIVED, now.minusDays(9));
        email(demo, lucas, "Route analytics demo invite", "Invitation for your ops team next Tuesday.",
                EmailStatus.REPLIED, now.minusDays(11));
    }

    private Company company(User demo, String name, String industry) {
        Company company = new Company();
        company.setName(name);
        company.setIndustry(industry);
        company.setUser(demo);
        return companyRepository.save(company);
    }

    private Customer customer(User demo, String name, String email, String phone,
                              Company company, String position, String status, String notes) {
        Customer customer = new Customer();
        customer.setName(name);
        customer.setEmail(email);
        customer.setPhone(phone);
        customer.setCompany(company);
        customer.setCompanyName(company.getName());
        customer.setPosition(position);
        customer.setStatus(status);
        customer.setNotes(notes);
        customer.setUser(demo);
        return customerRepository.save(customer);
    }

    private void lead(User demo, String name, String company, String value,
                      LeadStatus status, LocalDateTime createdAt) {
        Lead lead = new Lead();
        lead.setName(name);
        lead.setCompany(company);
        lead.setValue(new BigDecimal(value));
        lead.setStatus(status);
        lead.setCreatedAt(createdAt);
        lead.setUser(demo);
        leadRepository.save(lead);
    }

    private void task(User demo, Customer customer, String title, String description,
                      TaskStatus status, TaskPriority priority, LocalDateTime dueDate) {
        Task task = new Task();
        task.setTitle(title);
        task.setDescription(description);
        task.setCustomerId(String.valueOf(customer.getId()));
        task.setStatus(status);
        task.setPriority(priority);
        task.setDueDate(dueDate);
        task.setAssignedTo("Demo User");
        task.setUser(demo);
        taskRepository.save(task);
    }

    private void activity(User demo, Customer customer, String title, String description,
                          ActivityType type, LocalDateTime createdAt) {
        Activity activity = new Activity();
        activity.setCustomerId(String.valueOf(customer.getId()));
        activity.setTitle(title);
        activity.setDescription(description);
        activity.setType(type);
        activity.setCreatedAt(createdAt);
        activity.setUpdatedAt(createdAt);
        activity.setUser(demo);
        activityRepository.save(activity);
    }

    private void email(User demo, Customer customer, String subject, String body,
                       EmailStatus status, LocalDateTime sentAt) {
        Email email = new Email();
        email.setCustomerId(String.valueOf(customer.getId()));
        email.setSubject(subject);
        email.setBody(body);
        email.setFromAddress("demo@crm.example");
        email.setToAddress(customer.getEmail());
        email.setStatus(status);
        email.setSentAt(sentAt);
        email.setCreatedAt(sentAt);
        email.setUser(demo);
        emailRepository.save(email);
    }
}
