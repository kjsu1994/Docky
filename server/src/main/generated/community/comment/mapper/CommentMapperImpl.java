package community.comment.mapper;

import community.comment.dto.CommentDto;
import community.comment.entity.Comment;
import community.member.entity.Member;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.processing.Generated;
import org.springframework.stereotype.Component;

@Generated(
    value = "org.mapstruct.ap.MappingProcessor",
    date = "2026-03-06T16:39:42+0900",
    comments = "version: 1.5.3.Final, compiler: IncrementalProcessingEnvironment from gradle-language-java-7.6.1.jar, environment: Java 17.0.13 (Eclipse Adoptium)"
)
@Component
public class CommentMapperImpl implements CommentMapper {

    @Override
    public Comment commentPostDtoToComment(CommentDto.Post commentPostDto) {
        if ( commentPostDto == null ) {
            return null;
        }

        Comment comment = new Comment();

        comment.setCommentId( commentPostDto.getCommentId() );
        comment.setContents( commentPostDto.getContents() );

        return comment;
    }

    @Override
    public Comment commentPatchDtoToComment(CommentDto.Patch commentPatchDto) {
        if ( commentPatchDto == null ) {
            return null;
        }

        Comment comment = new Comment();

        comment.setCommentId( commentPatchDto.getCommentId() );
        comment.setContents( commentPatchDto.getContents() );

        return comment;
    }

    @Override
    public CommentDto.Response commentToCommentResponse(Comment comment) {
        if ( comment == null ) {
            return null;
        }

        CommentDto.Response response = new CommentDto.Response();

        response.setMemberId( commentMemberMemberId( comment ) );
        response.setMember( commentMemberResponse( comment.getMember() ) );
        response.setCommentId( comment.getCommentId() );
        response.setContents( comment.getContents() );
        response.setLikeCount( comment.getLikeCount() );
        response.setCreatedAt( comment.getCreatedAt() );
        response.setModifiedAt( comment.getModifiedAt() );

        return response;
    }

    @Override
    public CommentDto.InfoResponse commentToCommentInfoResponse(Comment comment) {
        if ( comment == null ) {
            return null;
        }

        CommentDto.InfoResponse infoResponse = new CommentDto.InfoResponse();

        infoResponse.setMember( commentMemberResponse( comment.getMember() ) );
        infoResponse.setCommentId( comment.getCommentId() );
        infoResponse.setContents( comment.getContents() );
        infoResponse.setLikeCount( comment.getLikeCount() );
        infoResponse.setCreatedAt( comment.getCreatedAt() );
        infoResponse.setModifiedAt( comment.getModifiedAt() );
        infoResponse.setCreatorLevel( comment.getCreatorLevel() );

        return infoResponse;
    }

    @Override
    public List<CommentDto.InfoResponse> commentToCommentResponses(List<Comment> comments) {
        if ( comments == null ) {
            return null;
        }

        List<CommentDto.InfoResponse> list = new ArrayList<CommentDto.InfoResponse>( comments.size() );
        for ( Comment comment : comments ) {
            list.add( commentToCommentInfoResponse( comment ) );
        }

        return list;
    }

    private Long commentMemberMemberId(Comment comment) {
        if ( comment == null ) {
            return null;
        }
        Member member = comment.getMember();
        if ( member == null ) {
            return null;
        }
        long memberId = member.getMemberId();
        return memberId;
    }
}
