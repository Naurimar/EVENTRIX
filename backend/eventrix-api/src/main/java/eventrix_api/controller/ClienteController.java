
package eventrix_api.controller;

import eventrix_api.model.Cliente;
import eventrix_api.repository.CuentasAdminRepository;
import eventrix_api.service.ClienteService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/v1/clientes")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class ClienteController {

    private final ClienteService clienteService;
    private final CuentasAdminRepository cuentas;
    private final eventrix_api.service.CuentaEstadoService cuentaEstado;

    public ClienteController(ClienteService clienteService, CuentasAdminRepository cuentas,
                             eventrix_api.service.CuentaEstadoService cuentaEstado) {
        this.clienteService = clienteService;
        this.cuentas = cuentas;
        this.cuentaEstado = cuentaEstado;
    }

    /** Desactiva (con motivo) o reactiva la cuenta de un cliente registrado. */
    @PatchMapping("/{id}/estado")
    public Cliente cambiarEstado(@PathVariable Integer id,
                                 @RequestParam boolean activo,
                                 @RequestParam(required = false) String motivo) {
        if (!CuentasAdminRepository.esCuenta(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Solo las cuentas registradas en la plataforma se pueden desactivar.");
        }
        if (!cuentaEstado.cambiar(cuentas.idUsuarioDeCuenta(id), "CLIENTE", activo, motivo)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el cliente solicitado.");
        }
        return cuentas.buscarCliente(id);
    }

    @GetMapping
    public List<Cliente> listar() {
        List<Cliente> todos = new ArrayList<>(clienteService.listarClientes());
        todos.addAll(cuentas.listarClientes());
        todos.sort(Comparator.comparing(
                c -> c.getNombre() == null ? "" : c.getNombre().toLowerCase()));
        return todos;
    }

    @GetMapping("/{id}")
    public ResponseEntity<Cliente> buscar(@PathVariable Integer id) {
        if (CuentasAdminRepository.esCuenta(id)) {
            Cliente cuenta = cuentas.buscarCliente(id);
            return cuenta == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(cuenta);
        }
        return clienteService.buscarPorId(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<Cliente> crear(@RequestBody Cliente cliente) {
        cliente.setIdCliente(null);
        Cliente nuevo = clienteService.guardarCliente(cliente);
        return ResponseEntity.status(HttpStatus.CREATED).body(nuevo);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Cliente> actualizar(
            @PathVariable Integer id,
            @RequestBody Cliente datos) {

        if (CuentasAdminRepository.esCuenta(id)) {
            if (datos.getNombre() == null || datos.getNombre().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio.");
            }
            if (!cuentas.actualizarCliente(id, datos.getNombre().trim())) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(cuentas.buscarCliente(id));
        }

        return clienteService.buscarPorId(id)
                .map(cliente -> {
                    cliente.setDocumento(datos.getDocumento());
                    cliente.setNombre(datos.getNombre());
                    cliente.setTelefono(datos.getTelefono());
                    cliente.setCorreo(datos.getCorreo());

                    return ResponseEntity.ok(
                            clienteService.guardarCliente(cliente)
                    );
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        if (CuentasAdminRepository.esCuenta(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Las cuentas registradas no se eliminan. Puedes desactivarla para conservar su historial.");
        }
        boolean eliminado = clienteService.eliminarCliente(id);

        return eliminado
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
