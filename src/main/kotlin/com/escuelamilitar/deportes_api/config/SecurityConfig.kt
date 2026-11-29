package com.escuelamilitar.deportes_api.config

import com.escuelamilitar.deportes_api.repository.UsuarioRepository
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import jakarta.servlet.http.HttpServletResponse
import java.util.Locale

@Configuration
class SecurityConfig {
    @Bean fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    fun usuarios(repository: UsuarioRepository) = UserDetailsService { correo ->
        val usuario = repository.findByCorreo(correo.trim().lowercase(Locale.ROOT))
            ?: throw UsernameNotFoundException("Credenciales inválidas")
        User.withUsername(usuario.correo).password(usuario.passwordHash)
            .roles(usuario.rol.name).disabled(!usuario.activo).build()
    }

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http.csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests {
                it.requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/v1/salud").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/v1/estado", "/api/v1/canchas", "/api/v1/canchas/*").authenticated()
                    .requestMatchers("/api/v1/reservas", "/api/v1/reservas/**").authenticated()
                    .requestMatchers("/api/v1/eventos", "/api/v1/eventos/**", "/api/v1/equipos", "/api/v1/equipos/**",
                        "/api/v1/esperas", "/api/v1/esperas/**", "/api/v1/notificaciones/**").authenticated()
                    .anyRequest().hasRole("ADMIN")
            }
            .httpBasic { basic -> basic.authenticationEntryPoint { _, response, _ ->
                error(response, 401, "Inicia sesión con una cuenta activa.")
            } }
            .exceptionHandling { it.accessDeniedHandler { _, response, _ ->
                error(response, 403, "Esta acción requiere una cuenta administradora.")
            } }
        return http.build()
    }

    private fun error(response: HttpServletResponse, status: Int, mensaje: String) {
        response.status = status
        response.contentType = "application/json;charset=UTF-8"
        response.writer.write("{\"mensaje\":\"$mensaje\"}")
    }
}
