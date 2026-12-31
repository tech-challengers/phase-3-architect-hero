package br.com.architecthero.notification.infrastructure.config;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.messaging.RetryPolicy;
import br.com.architecthero.notification.application.port.NotificationSenderPort;
import br.com.architecthero.notification.application.port.SchedulingGatewayPort;
import br.com.architecthero.notification.application.port.ResponseTokenPort;
import br.com.architecthero.notification.application.usecase.DeliverResponsesUseCase;
import br.com.architecthero.notification.application.usecase.DispatchRemindersUseCase;
import br.com.architecthero.notification.application.usecase.GiveUpEmailUseCase;
import br.com.architecthero.notification.application.usecase.GiveUpEmailsUseCase;
import br.com.architecthero.notification.application.usecase.ProcessAppointmentEventUseCase;
import br.com.architecthero.notification.application.usecase.RespondNotificationUseCase;
import br.com.architecthero.notification.application.usecase.SendEmailUseCase;
import br.com.architecthero.notification.application.usecase.ViewNotificationUseCase;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.domain.repository.ProcessedEventRepositoryPort;
import br.com.architecthero.notification.domain.repository.SchedulingResponseRepositoryPort;
import br.com.architecthero.notification.infrastructure.client.RestSchedulingGateway;
import br.com.architecthero.notification.infrastructure.client.SimulatedSchedulingGateway;
import br.com.architecthero.notification.infrastructure.mail.SmtpNotificationSender;
import br.com.architecthero.notification.infrastructure.security.HmacResponseTokenAdapter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/** Os casos de uso não usam anotações do Spring; são criados aqui. */
@Configuration
public class UseCaseConfig {

    @Bean
    public ResponseTokenPort responseTokenPort(NotificationProperties properties) {
        return new HmacResponseTokenAdapter(properties.tokenSecret());
    }

    /**
     * Motor de templates só dos e-mails (HTML e texto). Não é um bean, para não desligar o motor
     * configurado pelo Spring Boot, que renderiza a página de resposta.
     */
    private static TemplateEngine mailTemplateEngine() {
        ClassLoaderTemplateResolver html = new ClassLoaderTemplateResolver();
        html.setPrefix("templates/email/");
        html.setResolvablePatterns(java.util.Set.of("*.html"));
        html.setTemplateMode(TemplateMode.HTML);
        html.setCharacterEncoding("UTF-8");
        html.setOrder(1);

        ClassLoaderTemplateResolver text = new ClassLoaderTemplateResolver();
        text.setPrefix("templates/email/");
        text.setResolvablePatterns(java.util.Set.of("*.txt"));
        text.setTemplateMode(TemplateMode.TEXT);
        text.setCharacterEncoding("UTF-8");
        text.setOrder(2);

        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.addTemplateResolver(html);
        engine.addTemplateResolver(text);
        return engine;
    }

    @Bean
    public NotificationSenderPort notificationSenderPort(
            JavaMailSender mailSender,
            NotificationProperties properties
    ) {
        return new SmtpNotificationSender(mailSender, mailTemplateEngine(), properties.mailFrom());
    }

    @Bean
    public ProcessAppointmentEventUseCase processAppointmentEventUseCase(
            NotificationRepositoryPort notifications,
            EmailDeliveryRepositoryPort emails,
            ProcessedEventRepositoryPort processedEvents,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock
    ) {
        return new ProcessAppointmentEventUseCase(notifications, emails, processedEvents, transactionRunner, clock);
    }

    @Bean
    public SendEmailUseCase sendEmailUseCase(
            EmailDeliveryRepositoryPort emails,
            NotificationRepositoryPort notifications,
            NotificationSenderPort sender,
            ResponseTokenPort tokens,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock,
            NotificationProperties properties
    ) {
        return new SendEmailUseCase(emails, notifications, sender, tokens, transactionRunner, clock,
                properties.publicBaseUrl());
    }

    @Bean
    public GiveUpEmailsUseCase giveUpEmailsUseCase(
            EmailDeliveryRepositoryPort emails, TransactionRunnerPort transactionRunner, ClockProvider clock
    ) {
        return new GiveUpEmailsUseCase(emails, transactionRunner, clock);
    }

    @Bean
    public ViewNotificationUseCase viewNotificationUseCase(
            NotificationRepositoryPort notifications, ResponseTokenPort tokens, ClockProvider clock
    ) {
        return new ViewNotificationUseCase(notifications, tokens, clock);
    }

    @Bean
    public RespondNotificationUseCase respondNotificationUseCase(
            NotificationRepositoryPort notifications,
            SchedulingResponseRepositoryPort schedulingResponses,
            EmailDeliveryRepositoryPort emails,
            ResponseTokenPort tokens,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock
    ) {
        return new RespondNotificationUseCase(notifications, schedulingResponses, emails, tokens,
                transactionRunner, clock);
    }

    @Bean
    public GiveUpEmailUseCase giveUpEmailUseCase(
            EmailDeliveryRepositoryPort emails, TransactionRunnerPort transactionRunner, ClockProvider clock
    ) {
        return new GiveUpEmailUseCase(emails, transactionRunner, clock);
    }

    @Bean
    public DispatchRemindersUseCase dispatchRemindersUseCase(
            EmailDeliveryRepositoryPort emails,
            SendEmailUseCase sendEmail,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock
    ) {
        return new DispatchRemindersUseCase(emails, sendEmail, transactionRunner, clock);
    }

    /** Cliente real, ou o simulado quando {@code notification.scheduling.mode=SIMULATED} (perfil {@code local}). */
    @Bean
    public SchedulingGatewayPort schedulingGatewayPort(NotificationProperties properties) {
        NotificationProperties.Scheduling scheduling = properties.scheduling();
        if (scheduling.mode() == NotificationProperties.Scheduling.Mode.SIMULATED) {
            return new SimulatedSchedulingGateway();
        }
        return new RestSchedulingGateway(scheduling.baseUrl(), scheduling.callbackSecret());
    }

    @Bean
    public DeliverResponsesUseCase deliverResponsesUseCase(
            SchedulingResponseRepositoryPort responses,
            NotificationRepositoryPort notifications,
            SchedulingGatewayPort gateway,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock,
            RetryPolicy retryPolicy
    ) {
        return new DeliverResponsesUseCase(responses, notifications, gateway, transactionRunner, clock, retryPolicy);
    }
}
