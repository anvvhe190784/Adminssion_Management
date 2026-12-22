package com.admission.applicant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"com.admission.applicant", "com.admission.common"})
public class ApplicantServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApplicantServiceApplication.class, args);
    }
}
