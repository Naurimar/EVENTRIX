
package eventrix_api.service;

import eventrix_api.model.Cliente;
import eventrix_api.repository.ClienteRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;

    public ClienteService(ClienteRepository clienteRepository) {
        this.clienteRepository = clienteRepository;
    }

    // Consultar todos los clientes
    public List<Cliente> listarClientes() {
        return clienteRepository.findAll();
    }

    // Buscar un cliente por su ID
    public Optional<Cliente> buscarPorId(Integer id) {
        return clienteRepository.findById(id);
    }

    // Registrar o actualizar un cliente
    public Cliente guardarCliente(Cliente cliente) {
        if (cliente == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Los datos del cliente son obligatorios.");
        }
        cliente.setDocumento(Validaciones.digitos(cliente.getDocumento(), "El documento", 5, 15, true));
        cliente.setNombre(Validaciones.nombre(cliente.getNombre(), "El nombre", true));
        cliente.setTelefono(Validaciones.telefono(cliente.getTelefono(), "El teléfono", false));
        cliente.setCorreo(Validaciones.correo(cliente.getCorreo(), "El correo", false));
        if (cliente.getIdCiudad() == null || cliente.getIdCiudad() <= 0) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Selecciona la ciudad del cliente.");
        }
        return clienteRepository.save(cliente);
    }

    // Eliminar un cliente por ID
    public boolean eliminarCliente(Integer id) {
        if (!clienteRepository.existsById(id)) {
            return false;
        }

        clienteRepository.deleteById(id);
        return true;
    }
}
