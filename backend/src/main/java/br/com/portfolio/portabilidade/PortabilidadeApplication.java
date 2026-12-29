package br.com.portfolio.portabilidade;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PortabilidadeApplication {

	public static void main(String[] args) {
		SpringApplication.run(PortabilidadeApplication.class, args);
	}

}
