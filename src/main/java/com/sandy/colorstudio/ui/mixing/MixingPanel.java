package com.sandy.colorstudio.ui.mixing;

import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.core.mixing.MixingModel ;
import com.sandy.colorstudio.core.mixing.MixingModels ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.common.SectionPanel ;

import javax.swing.DefaultListCellRenderer ;
import javax.swing.JButton ;
import javax.swing.JComboBox ;
import javax.swing.JLabel ;
import javax.swing.JList ;
import javax.swing.JPanel ;
import javax.swing.JScrollPane ;
import java.awt.BorderLayout ;
import java.awt.Component ;

/**
 * Column 2, bottom left (beside the custom palette): the mixing pane. The board (wells and mixing zone) on
 * the left, the result and its explanation on the right. The header holds
 * the mixing model and Clear; the target strip and search sit above the board.
 */
public class MixingPanel extends SectionPanel {

    private final JComboBox<MixingModel> modelBox = new JComboBox<>( MixingModels.ALL.toArray( new MixingModel[0] ) ) ;
    private boolean syncing ;

    public MixingPanel( StudioModel model, MixSearchRunner runner ) {
        super( "Mixing" ) ;

        JLabel modelLabel = new JLabel( "Model:" ) ;
        modelLabel.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        modelBox.setRenderer( new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent( JList<?> list, Object value, int index, boolean sel, boolean focus ) {
                super.getListCellRendererComponent( list, value, index, sel, focus ) ;
                if( value instanceof MixingModel m ) setText( m.displayName() ) ;
                return this ;
            }
        } ) ;
        modelBox.setToolTipText( "<html>Wheel vector: averages positions on the wheel (opposite hues cancel, like paint).<br>"
                                 + "Linear RGB: averages the colours as light.</html>" ) ;
        modelBox.addActionListener( e -> {
            if( syncing ) return ;
            MixingModel m = (MixingModel) modelBox.getSelectedItem() ;
            if( m != null ) model.setMixing( model.getMixing().withModel( m.id() ) ) ;
        } ) ;

        JButton clear = new JButton( "Clear" ) ;
        clear.setToolTipText( "Empty all the wells and clear the target" ) ;
        Icons.iconOnly( clear, Glyph.TRASH ) ;
        clear.addActionListener( e -> model.clearMixing() ) ;

        addHeaderControl( modelLabel ) ;
        addHeaderControl( modelBox ) ;
        addHeaderControl( clear ) ;

        JScrollPane result = new JScrollPane( new ResultBlock( model ),
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER ) ;
        result.setBorder( null ) ;

        JPanel body = new JPanel( new BorderLayout() ) ;
        body.add( new TargetStrip( model, runner ), BorderLayout.NORTH ) ;
        body.add( new MixingBoard( model ), BorderLayout.CENTER ) ;
        body.add( result,                   BorderLayout.EAST ) ;
        setBody( body ) ;

        sync( model ) ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.MixingChanged ) {
                sync( model ) ;
                clear.setEnabled( !model.getMixing().isEmpty() ) ;
            }
        } ) ;
        clear.setEnabled( !model.getMixing().isEmpty() ) ;
    }

    private void sync( StudioModel model ) {
        syncing = true ;
        try {
            modelBox.setSelectedItem( model.getMixingModel() ) ;
            int n = model.getMixing().ingredients().size() ;
            setSubtitle( n == 0 ? "empty" : n + ( n == 1 ? " colour" : " colours" ) + " · " + model.getMixing().totalParts() + " parts" ) ;
        }
        finally {
            syncing = false ;
        }
    }
}
