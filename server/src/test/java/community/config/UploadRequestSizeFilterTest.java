package community.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.servlet.FilterChain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class UploadRequestSizeFilterTest {
    private static final int MIB = 1024 * 1024;

    @Test
    void oversizedImageMultipartRequestIsRejectedBeforeControllerChain() throws Exception {
        UploadRequestSizeFilter filter = new UploadRequestSizeFilter();
        MockHttpServletRequest request = multipart("POST", "/image/upload", 7 * MIB);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("upload request is too large");
        verify(chain, never()).doFilter(request, response);
    }

    @Test
    void oversizedAdminBannerImageMultipartRequestIsRejectedBeforeControllerChain() throws Exception {
        UploadRequestSizeFilter filter = new UploadRequestSizeFilter();
        MockHttpServletRequest request = multipart("POST", "/admin/banners/image", 7 * MIB);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("upload request is too large");
        verify(chain, never()).doFilter(request, response);
    }

    @Test
    void streamingMultipartUploadIsLeftToStreamingAndGlobalLimits() throws Exception {
        UploadRequestSizeFilter filter = new UploadRequestSizeFilter();
        MockHttpServletRequest request = multipart("POST", "/admin/streaming/videos", 7 * MIB);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void nonMultipartRequestIsNotLimitedByUploadFilter() throws Exception {
        UploadRequestSizeFilter filter = new UploadRequestSizeFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/image/upload");
        request.setContentType("application/json");
        request.setContent(new byte[7 * MIB]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void oversizedOptimizerJsonRequestIsRejectedBeforeControllerChain() throws Exception {
        UploadRequestSizeFilter filter = new UploadRequestSizeFilter();
        MockHttpServletRequest request = json("POST", "/optimizer/optimize", 20 * 1024);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("request is too large");
        verify(chain, never()).doFilter(request, response);
    }

    @Test
    void legacyOptimizerJsonPathUsesSameRequestSizeLimit() throws Exception {
        UploadRequestSizeFilter filter = new UploadRequestSizeFilter();
        MockHttpServletRequest request = json("POST", "/api/optimizer/optimize", 20 * 1024);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        verify(chain, never()).doFilter(request, response);
    }

    @Test
    void normalOptimizerJsonRequestContinuesToControllerChain() throws Exception {
        UploadRequestSizeFilter filter = new UploadRequestSizeFilter();
        MockHttpServletRequest request = json("POST", "/optimizer/optimize", 1024);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    private MockHttpServletRequest multipart(String method, String path, int size) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setContentType("multipart/form-data; boundary=test");
        request.setContent(new byte[size]);
        return request;
    }

    private MockHttpServletRequest json(String method, String path, int size) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setContentType("application/json");
        request.setContent(new byte[size]);
        return request;
    }
}
